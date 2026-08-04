import assert from "node:assert/strict";
import test from "node:test";

import worker from "../src/index.js";

const TOKEN = "test-token-with-enough-entropy-for-the-test";
const FILE_NAME = "lista-compras-2026-08-04_12-30-00.sqlite";

test("health check is public", async () => {
  const response = await call(new Request("https://example.test/health"));
  assert.equal(response.status, 200);
  assert.deepEqual(await response.json(), {
    ok: true,
    service: "dragonboard-backup-api",
  });
});

test("private routes require the bearer token", async () => {
  const response = await call(new Request("https://example.test/v1/backups"));
  assert.equal(response.status, 401);
  assert.equal((await response.json()).error, "unauthorized");
});

test("valid SQLite upload is stored with checksum metadata", async () => {
  const bucket = new BucketMock();
  const database = sqliteBuffer();
  const response = await call(new Request(
    `https://example.test/v1/backups/${FILE_NAME}`,
    {
      method: "PUT",
      headers: {
        Authorization: `Bearer ${TOKEN}`,
        "Content-Type": "application/vnd.sqlite3",
        "X-Database-Version": "16",
      },
      body: database,
    },
  ), bucket);

  assert.equal(response.status, 201);
  const result = await response.json();
  assert.equal(result.ok, true);
  assert.equal(result.fileName, FILE_NAME);
  assert.equal(result.sizeBytes, database.byteLength);
  assert.match(result.sha256, /^[0-9a-f]{64}$/);
  assert.equal(bucket.lastPut.key, FILE_NAME);
  assert.equal(bucket.lastPut.options.customMetadata.schemaVersion, "16");
  assert.equal(bucket.lastPut.options.customMetadata.sha256, result.sha256);
});

test("invalid SQLite and mismatched checksum are rejected", async () => {
  const bucket = new BucketMock();
  const invalid = new Uint8Array(4096);
  let response = await uploadRequest(invalid, bucket);
  assert.equal(response.status, 400);
  assert.equal((await response.json()).error, "invalid_sqlite");

  response = await uploadRequest(sqliteBuffer(), bucket, {
    "X-Backup-SHA256": "0".repeat(64),
  });
  assert.equal(response.status, 400);
  assert.equal((await response.json()).error, "checksum_mismatch");
  assert.equal(bucket.lastPut, null);
});

test("retention keeps only the fourteen newest managed backups", async () => {
  const bucket = new BucketMock();
  for (let day = 1; day <= 15; day += 1) {
    const name = `lista-compras-2026-07-${String(day).padStart(2, "0")}_10-00-00.sqlite`;
    bucket.objects.set(name, storedObject(name, day));
  }

  const response = await uploadRequest(sqliteBuffer(), bucket);
  assert.equal(response.status, 201);
  await Promise.all(bucket.pending);
  assert.equal(bucket.deleted.length, 2);
  assert.ok(bucket.deleted.includes("lista-compras-2026-07-01_10-00-00.sqlite"));
  assert.ok(bucket.deleted.includes("lista-compras-2026-07-02_10-00-00.sqlite"));
});

async function uploadRequest(body, bucket, extraHeaders = {}) {
  return call(new Request(`https://example.test/v1/backups/${FILE_NAME}`, {
    method: "PUT",
    headers: {
      Authorization: `Bearer ${TOKEN}`,
      ...extraHeaders,
    },
    body,
  }), bucket);
}

async function call(request, bucket = new BucketMock()) {
  const pending = [];
  bucket.pending = pending;
  return worker.fetch(request, {
    BACKUP_API_TOKEN: TOKEN,
    BACKUP_BUCKET: bucket,
  }, {
    waitUntil(promise) {
      pending.push(promise);
    },
  });
}

function sqliteBuffer() {
  const data = new Uint8Array(4096);
  data.set(new TextEncoder().encode("SQLite format 3\0"));
  return data;
}

function storedObject(key, day, data = sqliteBuffer()) {
  return {
    key,
    size: data.byteLength,
    uploaded: new Date(Date.UTC(2026, 6, day)),
    customMetadata: {},
  };
}

class BucketMock {
  constructor() {
    this.objects = new Map();
    this.lastPut = null;
    this.deleted = [];
    this.pending = [];
  }

  async put(key, data, options) {
    this.lastPut = { key, data, options };
    this.objects.set(key, {
      ...storedObject(key, 31, data),
      customMetadata: options.customMetadata,
    });
  }

  async list() {
    return {
      objects: Array.from(this.objects.values()),
      truncated: false,
    };
  }

  async get(key) {
    return this.objects.get(key) || null;
  }

  async delete(keys) {
    const list = Array.isArray(keys) ? keys : [keys];
    this.deleted.push(...list);
    for (const key of list) this.objects.delete(key);
  }
}
