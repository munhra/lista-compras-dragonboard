const BACKUP_PREFIX = "lista-compras-";
const BACKUP_NAME = /^lista-compras-\d{4}-\d{2}-\d{2}_\d{2}-\d{2}-\d{2}\.sqlite$/;
const SQLITE_HEADER = new TextEncoder().encode("SQLite format 3\0");
const MIN_BACKUP_BYTES = 4096;
const MAX_BACKUP_BYTES = 50 * 1024 * 1024;
const RETENTION_COUNT = 14;

export default {
  async fetch(request, env, ctx) {
    try {
      const url = new URL(request.url);

      if (request.method === "GET" && url.pathname === "/health") {
        return json({ ok: true, service: "dragonboard-backup-api" });
      }

      if (!(await isAuthorized(request, env.BACKUP_API_TOKEN))) {
        return json({ ok: false, error: "unauthorized" }, 401, {
          "WWW-Authenticate": "Bearer",
        });
      }

      if (request.method === "GET" && url.pathname === "/v1/backups") {
        return listBackups(env.BACKUP_BUCKET);
      }

      const fileName = backupNameFromPath(url.pathname);
      if (!fileName) {
        return json({ ok: false, error: "not_found" }, 404);
      }

      if (request.method === "PUT") {
        return uploadBackup(request, env.BACKUP_BUCKET, ctx, fileName);
      }

      if (request.method === "GET") {
        return downloadBackup(env.BACKUP_BUCKET, fileName);
      }

      return json({ ok: false, error: "method_not_allowed" }, 405, {
        Allow: "GET, PUT",
      });
    } catch (error) {
      console.error("backup request failed", error);
      return json({ ok: false, error: "internal_error" }, 500);
    }
  },
};

async function isAuthorized(request, secret) {
  if (!secret) return false;
  const actual = request.headers.get("Authorization") || "";
  const expected = `Bearer ${secret}`;
  const encoder = new TextEncoder();
  const [actualHash, expectedHash] = await Promise.all([
    crypto.subtle.digest("SHA-256", encoder.encode(actual)),
    crypto.subtle.digest("SHA-256", encoder.encode(expected)),
  ]);
  const left = new Uint8Array(actualHash);
  const right = new Uint8Array(expectedHash);
  let difference = 0;
  for (let index = 0; index < left.length; index += 1) {
    difference |= left[index] ^ right[index];
  }
  return difference === 0;
}

function backupNameFromPath(pathname) {
  const prefix = "/v1/backups/";
  if (!pathname.startsWith(prefix)) return null;
  let fileName;
  try {
    fileName = decodeURIComponent(pathname.slice(prefix.length));
  } catch (_error) {
    return null;
  }
  if (fileName.includes("/") || !BACKUP_NAME.test(fileName)) return null;
  return fileName;
}

async function uploadBackup(request, bucket, ctx, fileName) {
  const declaredLength = Number(request.headers.get("Content-Length"));
  if (Number.isFinite(declaredLength) && declaredLength > MAX_BACKUP_BYTES) {
    return json({ ok: false, error: "backup_too_large" }, 413);
  }

  const data = await request.arrayBuffer();
  if (data.byteLength < MIN_BACKUP_BYTES) {
    return json({ ok: false, error: "invalid_sqlite" }, 400);
  }
  if (data.byteLength > MAX_BACKUP_BYTES) {
    return json({ ok: false, error: "backup_too_large" }, 413);
  }
  if (!hasSqliteHeader(data)) {
    return json({ ok: false, error: "invalid_sqlite" }, 400);
  }

  const sha256 = await sha256Hex(data);
  const suppliedSha256 = (request.headers.get("X-Backup-SHA256") || "").toLowerCase();
  if (suppliedSha256 &&
      (!/^[0-9a-f]{64}$/.test(suppliedSha256) || suppliedSha256 !== sha256)) {
    return json({ ok: false, error: "checksum_mismatch" }, 400);
  }

  const uploadedAt = new Date().toISOString();
  const schemaVersion = request.headers.get("X-Database-Version") || "";
  const metadata = { sha256, uploadedAt };
  if (/^\d{1,4}$/.test(schemaVersion)) metadata.schemaVersion = schemaVersion;

  await bucket.put(fileName, data, {
    httpMetadata: { contentType: "application/vnd.sqlite3" },
    customMetadata: metadata,
  });

  ctx.waitUntil(pruneOldBackups(bucket));
  return json({
    ok: true,
    fileName,
    sizeBytes: data.byteLength,
    sha256,
    uploadedAt,
    retentionCount: RETENTION_COUNT,
  }, 201);
}

function hasSqliteHeader(data) {
  const bytes = new Uint8Array(data, 0, SQLITE_HEADER.length);
  for (let index = 0; index < SQLITE_HEADER.length; index += 1) {
    if (bytes[index] !== SQLITE_HEADER[index]) return false;
  }
  return true;
}

async function sha256Hex(data) {
  const digest = new Uint8Array(await crypto.subtle.digest("SHA-256", data));
  return Array.from(digest, (value) => value.toString(16).padStart(2, "0")).join("");
}

async function listBackups(bucket) {
  const objects = await managedObjects(bucket);
  return json({
    ok: true,
    retentionCount: RETENTION_COUNT,
    backups: objects.map((object) => ({
      fileName: object.key,
      sizeBytes: object.size,
      uploadedAt: object.uploaded instanceof Date
        ? object.uploaded.toISOString()
        : String(object.uploaded),
      sha256: object.customMetadata?.sha256 || null,
      schemaVersion: object.customMetadata?.schemaVersion || null,
    })),
  });
}

async function downloadBackup(bucket, fileName) {
  const object = await bucket.get(fileName);
  if (!object) return json({ ok: false, error: "not_found" }, 404);

  const headers = new Headers();
  object.writeHttpMetadata(headers);
  headers.set("Content-Type", "application/vnd.sqlite3");
  headers.set("Content-Length", String(object.size));
  headers.set("Content-Disposition", `attachment; filename="${fileName}"`);
  headers.set("Cache-Control", "no-store");
  if (object.httpEtag) headers.set("ETag", object.httpEtag);
  if (object.customMetadata?.sha256) {
    headers.set("X-Backup-SHA256", object.customMetadata.sha256);
  }
  return new Response(object.body, { status: 200, headers });
}

async function pruneOldBackups(bucket) {
  const objects = await managedObjects(bucket);
  const expired = objects.slice(RETENTION_COUNT).map((object) => object.key);
  if (expired.length > 0) await bucket.delete(expired);
}

async function managedObjects(bucket) {
  const objects = [];
  let cursor;
  do {
    const page = await bucket.list({
      prefix: BACKUP_PREFIX,
      cursor,
      limit: 1000,
      include: ["customMetadata"],
    });
    objects.push(...page.objects.filter((object) => BACKUP_NAME.test(object.key)));
    cursor = page.truncated ? page.cursor : undefined;
  } while (cursor);

  objects.sort((left, right) => {
    const time = new Date(right.uploaded).getTime() - new Date(left.uploaded).getTime();
    return time !== 0 ? time : right.key.localeCompare(left.key);
  });
  return objects;
}

function json(body, status = 200, extraHeaders = {}) {
  const headers = new Headers({
    "Content-Type": "application/json; charset=utf-8",
    "Cache-Control": "no-store",
    "X-Content-Type-Options": "nosniff",
    ...extraHeaders,
  });
  return new Response(JSON.stringify(body), { status, headers });
}
