package br.com.dragonboard.listacompras.backup;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;

import javax.net.ssl.HttpsURLConnection;

import br.com.dragonboard.listacompras.ShoppingDb;
import br.com.dragonboard.listacompras.server.HttpsSettings;

public final class CloudBackupClient {
    static final long MIN_BACKUP_BYTES = 4096L;
    static final long MAX_BACKUP_BYTES = 50L * 1024L * 1024L;
    private static final int CONNECT_TIMEOUT_MILLIS = 20_000;
    private static final int READ_TIMEOUT_MILLIS = 60_000;
    private static final int MAX_RESPONSE_BYTES = 16 * 1024;

    private final HttpsSettings settings;
    private final ConnectionFactory connections;

    public CloudBackupClient(HttpsSettings settings) {
        this(settings, new ConnectionFactory() {
            @Override public HttpsURLConnection open(URL url) throws IOException {
                return (HttpsURLConnection) url.openConnection();
            }
        });
    }

    CloudBackupClient(HttpsSettings settings, ConnectionFactory connections) {
        this.settings = settings;
        this.connections = connections;
    }

    public boolean isConfigured() {
        return settings.isBackupConfigured();
    }

    public CloudBackupReceipt upload(File source, String fileName) throws IOException {
        String endpoint = settings.backupApiUrl();
        String token = settings.backupApiToken();
        if (endpoint == null || token == null) {
            throw new IllegalStateException("Backup em nuvem ainda não configurado");
        }
        return upload(source, fileName, endpoint, token);
    }

    CloudBackupReceipt upload(File source, String fileName, String endpoint,
                              String token) throws IOException {
        if (!source.isFile() || source.length() < MIN_BACKUP_BYTES) {
            throw new IOException("A cópia SQLite está vazia ou incompleta");
        }
        if (source.length() > MAX_BACKUP_BYTES) {
            throw new IOException("O backup excede o limite de 50 MB da nuvem");
        }
        if (!BackupFilePolicy.isManagedBackup(fileName)) {
            throw new IllegalArgumentException("Nome do backup inválido");
        }

        String checksum = sha256(source);
        HttpsURLConnection connection = connections.open(new URL(
                endpoint + "/v1/backups/" + fileName));
        try {
            connection.setConnectTimeout(CONNECT_TIMEOUT_MILLIS);
            connection.setReadTimeout(READ_TIMEOUT_MILLIS);
            connection.setInstanceFollowRedirects(false);
            connection.setUseCaches(false);
            connection.setDoOutput(true);
            connection.setRequestMethod("PUT");
            connection.setFixedLengthStreamingMode((int) source.length());
            connection.setRequestProperty("Authorization", "Bearer " + token);
            connection.setRequestProperty("Content-Type", "application/vnd.sqlite3");
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("X-Backup-SHA256", checksum);
            connection.setRequestProperty("X-Database-Version",
                    String.valueOf(ShoppingDb.DB_VERSION));
            connection.setRequestProperty("User-Agent",
                    "ListaComprasDragonBoard/0.9 CloudBackup");

            OutputStream output = connection.getOutputStream();
            FileInputStream input = new FileInputStream(source);
            try {
                copy(input, output);
            } finally {
                try {
                    input.close();
                } finally {
                    output.close();
                }
            }

            int status = connection.getResponseCode();
            InputStream response = status >= 400 ? connection.getErrorStream() :
                    connection.getInputStream();
            byte[] body = response == null ? new byte[0] : readLimited(response);
            if (response != null) response.close();
            return parseResponse(status, body, fileName, source.length(), checksum);
        } finally {
            connection.disconnect();
        }
    }

    static CloudBackupReceipt parseResponse(int status, byte[] body,
                                            String expectedFileName,
                                            long expectedSize,
                                            String expectedChecksum)
            throws IOException {
        JSONObject json;
        try {
            json = new JSONObject(new String(body, "UTF-8"));
        } catch (Exception error) {
            throw new IOException("A API de backup retornou uma resposta inválida", error);
        }
        if (status != 201 || !json.optBoolean("ok")) {
            String error = json.optString("error", "");
            if (status == 401) throw new IOException("Token do backup em nuvem recusado");
            if (status == 413) throw new IOException("Backup recusado por exceder o limite");
            if ("checksum_mismatch".equals(error)) {
                throw new IOException("A nuvem recebeu um arquivo com checksum diferente");
            }
            if ("invalid_sqlite".equals(error)) {
                throw new IOException("A nuvem recusou o arquivo SQLite");
            }
            throw new IOException("A API de backup recusou o envio (HTTP " + status + ")");
        }
        String fileName = json.optString("fileName", "");
        long sizeBytes = json.optLong("sizeBytes", -1L);
        String checksum = json.optString("sha256", "").toLowerCase();
        String uploadedAt = json.optString("uploadedAt", "");
        if (!expectedFileName.equals(fileName) || expectedSize != sizeBytes ||
                !expectedChecksum.equals(checksum) || uploadedAt.length() == 0) {
            throw new IOException("A confirmação do backup em nuvem não corresponde ao arquivo");
        }
        return new CloudBackupReceipt(fileName, sizeBytes, checksum, uploadedAt);
    }

    static String sha256(File file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            FileInputStream input = new FileInputStream(file);
            try {
                byte[] buffer = new byte[64 * 1024];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    digest.update(buffer, 0, count);
                }
            } finally {
                input.close();
            }
            byte[] hash = digest.digest();
            char[] hex = "0123456789abcdef".toCharArray();
            char[] result = new char[hash.length * 2];
            for (int index = 0; index < hash.length; index++) {
                int value = hash[index] & 0xff;
                result[index * 2] = hex[value >>> 4];
                result[index * 2 + 1] = hex[value & 0x0f];
            }
            return new String(result);
        } catch (GeneralSecurityException impossible) {
            throw new IOException("SHA-256 indisponível", impossible);
        }
    }

    private static void copy(InputStream input, OutputStream output) throws IOException {
        byte[] buffer = new byte[64 * 1024];
        int count;
        while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
        output.flush();
    }

    private static byte[] readLimited(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[1024];
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (output.size() + count > MAX_RESPONSE_BYTES) {
                throw new IOException("Resposta da API de backup excedeu o limite");
            }
            output.write(buffer, 0, count);
        }
        return output.toByteArray();
    }

    interface ConnectionFactory {
        HttpsURLConnection open(URL url) throws IOException;
    }
}
