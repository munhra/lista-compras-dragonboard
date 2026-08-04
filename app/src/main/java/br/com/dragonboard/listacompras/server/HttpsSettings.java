package br.com.dragonboard.listacompras.server;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.KeyPairGeneratorSpec;
import android.util.Base64;

import java.math.BigInteger;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.util.Calendar;
import java.util.Locale;
import java.net.URL;

import javax.crypto.Cipher;
import javax.security.auth.x500.X500Principal;

public final class HttpsSettings {
    public static final String DEFAULT_SUBDOMAIN = "munhra-compras";
    private static final String PREFERENCES = "https_settings";
    private static final String SUBDOMAIN = "duckdns_subdomain";
    private static final String ENCRYPTED_TOKEN = "duckdns_token_encrypted";
    private static final String ENCRYPTED_WEB_CREDENTIALS = "web_credentials_encrypted";
    private static final String BACKUP_API_URL = "backup_api_url";
    private static final String ENCRYPTED_BACKUP_API_TOKEN = "backup_api_token_encrypted";
    private static final String TOKEN_KEY_ALIAS = "lista_compras_duckdns_token";
    private static final String AUTH_KEY_ALIAS = "lista_compras_web_credentials";
    private static final String BACKUP_KEY_ALIAS = "lista_compras_backup_api_token";

    private final Context appContext;
    private final SharedPreferences preferences;

    public HttpsSettings(Context context) {
        appContext = context.getApplicationContext();
        preferences = appContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
    }

    public synchronized boolean isConfigured() {
        return subdomain() != null && token() != null && webCredentials() != null;
    }

    public synchronized boolean importPrivateEnvironmentIfPresent()
            throws IOException, GeneralSecurityException {
        File source = new File(appContext.getFilesDir(), "https.env");
        if (!source.isFile()) return false;
        byte[] content = readLimited(source, 4096);
        String subdomain = null;
        String token = null;
        String webUsername = null;
        String webPassword = null;
        String backupApiUrl = null;
        String backupApiToken = null;
        String[] lines = new String(content, "UTF-8").split("\\r?\\n");
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.length() == 0 || trimmed.startsWith("#")) continue;
            int separator = trimmed.indexOf('=');
            if (separator <= 0) continue;
            String name = trimmed.substring(0, separator).trim();
            String value = unquote(trimmed.substring(separator + 1).trim());
            if ("DUCKDNS_SUBDOMAIN".equals(name)) subdomain = value;
            if ("DUCKDNS_TOKEN".equals(name)) token = value;
            if ("WEB_USERNAME".equals(name)) webUsername = value;
            if ("WEB_PASSWORD".equals(name)) webPassword = value;
            if ("BACKUP_API_URL".equals(name)) backupApiUrl = value;
            if ("BACKUP_API_TOKEN".equals(name)) backupApiToken = value;
        }
        save(subdomain == null ? DEFAULT_SUBDOMAIN : subdomain, token,
                webUsername, webPassword);
        if (backupApiUrl != null || backupApiToken != null) {
            saveBackup(backupApiUrl, backupApiToken);
        }
        if (!source.delete()) {
            throw new IOException("Não foi possível remover a importação HTTPS privada");
        }
        return true;
    }

    public synchronized String subdomain() {
        return normalizeSubdomain(preferences.getString(SUBDOMAIN, null));
    }

    public synchronized String hostname() {
        String value = subdomain();
        return value == null ? null : value + ".duckdns.org";
    }

    public synchronized String token() {
        return decryptPreference(ENCRYPTED_TOKEN, TOKEN_KEY_ALIAS);
    }

    public synchronized boolean isBackupConfigured() {
        return backupApiUrl() != null && backupApiToken() != null;
    }

    public synchronized String backupApiUrl() {
        return normalizeBackupApiUrl(preferences.getString(BACKUP_API_URL, null));
    }

    public synchronized String backupApiToken() {
        return decryptPreference(ENCRYPTED_BACKUP_API_TOKEN, BACKUP_KEY_ALIAS);
    }

    public synchronized String webUsername() {
        WebCredentials credentials = webCredentials();
        return credentials == null ? null : credentials.username;
    }

    public synchronized boolean verifyWebCredentials(String username, String password) {
        WebCredentials credentials = webCredentials();
        return credentials != null && WebCredentialVerifier.verify(
                username, password, credentials.username,
                credentials.salt, credentials.hash);
    }

    public synchronized void save(String subdomain, String token,
                                  String webUsername, String webPassword)
            throws GeneralSecurityException {
        String normalized = normalizeSubdomain(subdomain);
        String normalizedToken = token == null ? "" : token.trim();
        String normalizedUsername = normalizeUsername(webUsername);
        if (normalized == null) {
            throw new IllegalArgumentException("Subdomínio DuckDNS inválido");
        }
        if (!normalizedToken.matches("[A-Za-z0-9-]{20,128}")) {
            throw new IllegalArgumentException("Token DuckDNS inválido");
        }
        if (normalizedUsername == null) {
            throw new IllegalArgumentException("Usuário web inválido");
        }
        if (webPassword == null || webPassword.length() < 8 ||
                webPassword.length() > 128) {
            throw new IllegalArgumentException("Senha web deve ter entre 8 e 128 caracteres");
        }
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        byte[] hash = WebCredentialVerifier.derive(webPassword, salt);
        String authPayload = normalizedUsername + "\n" + SecurityBytes.toHex(salt) +
                "\n" + SecurityBytes.toHex(hash);
        String encryptedToken = encrypt(normalizedToken, TOKEN_KEY_ALIAS,
                "CN=Lista Compras DuckDNS", BigInteger.ONE);
        String encryptedCredentials = encrypt(authPayload, AUTH_KEY_ALIAS,
                "CN=Lista Compras Web", BigInteger.valueOf(2L));
        if (!preferences.edit().putString(SUBDOMAIN, normalized)
                .putString(ENCRYPTED_TOKEN, encryptedToken)
                .putString(ENCRYPTED_WEB_CREDENTIALS, encryptedCredentials).commit()) {
            throw new IllegalStateException("Não foi possível guardar a configuração privada");
        }
    }

    public synchronized void saveBackup(String apiUrl, String apiToken)
            throws GeneralSecurityException {
        String normalizedUrl = normalizeBackupApiUrl(apiUrl);
        String normalizedToken = apiToken == null ? "" : apiToken.trim();
        if (normalizedUrl == null) {
            throw new IllegalArgumentException("URL da API de backup inválida");
        }
        if (!normalizedToken.matches("[A-Za-z0-9_-]{48,128}")) {
            throw new IllegalArgumentException("Token da API de backup inválido");
        }
        String encryptedToken = encrypt(normalizedToken, BACKUP_KEY_ALIAS,
                "CN=Lista Compras Backup API", BigInteger.valueOf(3L));
        if (!preferences.edit()
                .putString(BACKUP_API_URL, normalizedUrl)
                .putString(ENCRYPTED_BACKUP_API_TOKEN, encryptedToken)
                .commit()) {
            throw new IllegalStateException(
                    "Não foi possível guardar a configuração privada do backup");
        }
    }

    private WebCredentials webCredentials() {
        String payload = decryptPreference(ENCRYPTED_WEB_CREDENTIALS, AUTH_KEY_ALIAS);
        if (payload == null) return null;
        String[] fields = payload.split("\\n", -1);
        if (fields.length != 3) return null;
        String username = normalizeUsername(fields[0]);
        if (username == null) return null;
        try {
            byte[] salt = SecurityBytes.fromHex(fields[1]);
            byte[] hash = SecurityBytes.fromHex(fields[2]);
            if (salt.length != 16 || hash.length != 32) return null;
            return new WebCredentials(username, salt, hash);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private String encrypt(String value, String alias, String subject,
                           BigInteger serial) throws GeneralSecurityException {
        PublicKey publicKey = loadOrCreatePublicKey(alias, subject, serial);
        Cipher cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding");
        cipher.init(Cipher.ENCRYPT_MODE, publicKey);
        return Base64.encodeToString(cipher.doFinal(bytes(value)), Base64.NO_WRAP);
    }

    private String decryptPreference(String preference, String alias) {
        String encoded = preferences.getString(preference, null);
        if (encoded == null || encoded.length() == 0) return null;
        try {
            KeyStore keys = keyStore();
            PrivateKey privateKey = (PrivateKey) keys.getKey(alias, null);
            if (privateKey == null) return null;
            Cipher cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding");
            cipher.init(Cipher.DECRYPT_MODE, privateKey);
            byte[] plain = cipher.doFinal(Base64.decode(encoded, Base64.NO_WRAP));
            return new String(plain, "UTF-8");
        } catch (Exception ignored) {
            return null;
        }
    }

    private PublicKey loadOrCreatePublicKey(String alias, String subject,
                                             BigInteger serial)
            throws GeneralSecurityException {
        KeyStore keys = keyStore();
        if (!keys.containsAlias(alias)) {
            Calendar start = Calendar.getInstance();
            Calendar end = Calendar.getInstance();
            end.add(Calendar.YEAR, 25);
            KeyPairGenerator generator = KeyPairGenerator.getInstance(
                    "RSA", "AndroidKeyStore");
            generator.initialize(new KeyPairGeneratorSpec.Builder(appContext)
                    .setAlias(alias)
                    .setSubject(new X500Principal(subject))
                    .setSerialNumber(serial)
                    .setStartDate(start.getTime())
                    .setEndDate(end.getTime())
                    .build());
            generator.generateKeyPair();
            keys = keyStore();
        }
        java.security.cert.Certificate certificate = keys.getCertificate(alias);
        if (certificate == null) throw new GeneralSecurityException("Chave segura indisponível");
        return certificate.getPublicKey();
    }

    private KeyStore keyStore() throws GeneralSecurityException {
        try {
            KeyStore keys = KeyStore.getInstance("AndroidKeyStore");
            keys.load(null);
            return keys;
        } catch (java.io.IOException error) {
            throw new GeneralSecurityException("Android Keystore indisponível", error);
        }
    }

    private String normalizeSubdomain(String value) {
        if (value == null) return null;
        String normalized = value.trim().toLowerCase(Locale.US);
        if (normalized.endsWith(".duckdns.org")) {
            normalized = normalized.substring(0,
                    normalized.length() - ".duckdns.org".length());
        }
        return normalized.matches("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?") ?
                normalized : null;
    }

    private String normalizeUsername(String value) {
        if (value == null) return null;
        String normalized = value.trim();
        return normalized.matches("[A-Za-z0-9._@-]{1,64}") ? normalized : null;
    }

    private String normalizeBackupApiUrl(String value) {
        if (value == null) return null;
        try {
            URL url = new URL(value.trim());
            String host = url.getHost() == null ? "" :
                    url.getHost().toLowerCase(Locale.US);
            int port = url.getPort();
            String path = url.getPath();
            boolean valid = "https".equalsIgnoreCase(url.getProtocol()) &&
                    host.matches("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?" +
                            "(?:\\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)*\\.workers\\.dev") &&
                    (port == -1 || port == 443) &&
                    (path == null || path.length() == 0 || "/".equals(path)) &&
                    url.getQuery() == null && url.getRef() == null &&
                    url.getUserInfo() == null;
            return valid ? "https://" + host : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private byte[] bytes(String value) {
        try {
            return value.getBytes("UTF-8");
        } catch (java.io.UnsupportedEncodingException impossible) {
            throw new AssertionError(impossible);
        }
    }

    private byte[] readLimited(File file, int maximum) throws IOException {
        FileInputStream input = new FileInputStream(file);
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[512];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (output.size() + count > maximum) {
                    throw new IOException("Arquivo HTTPS excede o limite permitido");
                }
                output.write(buffer, 0, count);
            }
            return output.toByteArray();
        } finally {
            input.close();
        }
    }

    private String unquote(String value) {
        if (value.length() >= 2 && ((value.startsWith("\"") && value.endsWith("\"")) ||
                (value.startsWith("'") && value.endsWith("'")))) {
            return value.substring(1, value.length() - 1);
        }
        return value;
    }

    private static final class WebCredentials {
        final String username;
        final byte[] salt;
        final byte[] hash;

        WebCredentials(String username, byte[] salt, byte[] hash) {
            this.username = username;
            this.salt = salt;
            this.hash = hash;
        }
    }
}
