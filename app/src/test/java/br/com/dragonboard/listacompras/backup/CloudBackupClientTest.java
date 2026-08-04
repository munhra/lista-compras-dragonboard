package br.com.dragonboard.listacompras.backup;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.security.cert.Certificate;

import javax.net.ssl.HttpsURLConnection;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public final class CloudBackupClientTest {
    private static final String FILE_NAME =
            "lista-compras-2026-08-04_12-30-00.sqlite";
    private static final String TOKEN =
            "test_token_with_more_than_forty_eight_characters_1234567890";

    @Test public void uploadsDatabaseWithAuthenticationAndChecksum() throws Exception {
        File database = sqliteFile();
        String checksum = CloudBackupClient.sha256(database);
        String response = "{\"ok\":true,\"fileName\":\"" + FILE_NAME +
                "\",\"sizeBytes\":" + database.length() +
                ",\"sha256\":\"" + checksum +
                "\",\"uploadedAt\":\"2026-08-04T15:30:00.000Z\"}";
        final FakeHttpsConnection connection = new FakeHttpsConnection(201, response);
        CloudBackupClient client = new CloudBackupClient(null,
                new CloudBackupClient.ConnectionFactory() {
                    @Override public HttpsURLConnection open(URL url) {
                        connection.openedUrl = url;
                        return connection;
                    }
                });

        CloudBackupReceipt receipt = client.upload(database, FILE_NAME,
                "https://example.workers.dev", TOKEN);

        assertEquals(FILE_NAME, receipt.fileName);
        assertEquals(database.length(), receipt.sizeBytes);
        assertEquals(checksum, receipt.sha256);
        assertEquals("Bearer " + TOKEN,
                connection.getRequestProperty("Authorization"));
        assertEquals(checksum,
                connection.getRequestProperty("X-Backup-SHA256"));
        assertEquals("16", connection.getRequestProperty("X-Database-Version"));
        assertEquals("/v1/backups/" + FILE_NAME, connection.openedUrl.getPath());
        assertArrayEquals(read(database), connection.uploaded.toByteArray());
        assertTrue(connection.disconnected);
    }

    @Test public void rejectsUnauthorizedResponseWithoutLeakingToken() throws Exception {
        File database = sqliteFile();
        final FakeHttpsConnection connection = new FakeHttpsConnection(
                401, "{\"ok\":false,\"error\":\"unauthorized\"}");
        CloudBackupClient client = new CloudBackupClient(null,
                new CloudBackupClient.ConnectionFactory() {
                    @Override public HttpsURLConnection open(URL url) {
                        return connection;
                    }
                });

        try {
            client.upload(database, FILE_NAME, "https://example.workers.dev", TOKEN);
            fail("Expected IOException");
        } catch (IOException error) {
            assertEquals("Token do backup em nuvem recusado", error.getMessage());
            assertTrue(!error.getMessage().contains(TOKEN));
        }
    }

    @Test public void rejectsConfirmationForAnotherFile() throws Exception {
        String checksum = repeat('a', 64);
        String response = "{\"ok\":true,\"fileName\":\"outro.sqlite\"," +
                "\"sizeBytes\":4096,\"sha256\":\"" + checksum +
                "\",\"uploadedAt\":\"2026-08-04T15:30:00.000Z\"}";
        try {
            CloudBackupClient.parseResponse(201,
                    response.getBytes(StandardCharsets.UTF_8), FILE_NAME, 4096L, checksum);
            fail("Expected IOException");
        } catch (IOException error) {
            assertTrue(error.getMessage().contains("não corresponde"));
        }
    }

    private File sqliteFile() throws IOException {
        File file = File.createTempFile("dragonboard-backup-", ".sqlite");
        file.deleteOnExit();
        byte[] data = new byte[4096];
        byte[] header = "SQLite format 3\0".getBytes(StandardCharsets.UTF_8);
        System.arraycopy(header, 0, data, 0, header.length);
        FileOutputStream output = new FileOutputStream(file);
        try {
            output.write(data);
        } finally {
            output.close();
        }
        return file;
    }

    private byte[] read(File file) throws IOException {
        InputStream input = new java.io.FileInputStream(file);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try {
            byte[] buffer = new byte[1024];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
        } finally {
            input.close();
        }
        return output.toByteArray();
    }

    private String repeat(char value, int count) {
        char[] result = new char[count];
        java.util.Arrays.fill(result, value);
        return new String(result);
    }

    private static final class FakeHttpsConnection extends HttpsURLConnection {
        final ByteArrayOutputStream uploaded = new ByteArrayOutputStream();
        final int status;
        final byte[] response;
        URL openedUrl;
        boolean disconnected;

        FakeHttpsConnection(int status, String response) throws Exception {
            super(new URL("https://example.workers.dev"));
            this.status = status;
            this.response = response.getBytes(StandardCharsets.UTF_8);
        }

        @Override public OutputStream getOutputStream() {
            return uploaded;
        }

        @Override public int getResponseCode() {
            return status;
        }

        @Override public InputStream getInputStream() {
            return new ByteArrayInputStream(response);
        }

        @Override public InputStream getErrorStream() {
            return new ByteArrayInputStream(response);
        }

        @Override public void disconnect() {
            disconnected = true;
        }

        @Override public boolean usingProxy() {
            return false;
        }

        @Override public void connect() {
        }

        @Override public String getCipherSuite() {
            return "TLS_TEST";
        }

        @Override public Certificate[] getLocalCertificates() {
            return null;
        }

        @Override public Certificate[] getServerCertificates() {
            return null;
        }

        @Override public Principal getPeerPrincipal() {
            return null;
        }

        @Override public Principal getLocalPrincipal() {
            return null;
        }
    }
}
