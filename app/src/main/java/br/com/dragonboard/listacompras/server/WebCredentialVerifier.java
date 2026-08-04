package br.com.dragonboard.listacompras.server;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

final class WebCredentialVerifier {
    private static final int ITERATIONS = 120000;
    private static final int HASH_BITS = 256;

    private WebCredentialVerifier() {
    }

    static byte[] derive(String password, byte[] salt) {
        char[] candidate = password == null ? new char[0] : password.toCharArray();
        PBEKeySpec specification = new PBEKeySpec(candidate, salt, ITERATIONS, HASH_BITS);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1")
                    .generateSecret(specification).getEncoded();
        } catch (GeneralSecurityException error) {
            throw new IllegalStateException("PBKDF2 indisponível", error);
        } finally {
            specification.clearPassword();
            java.util.Arrays.fill(candidate, '\0');
        }
    }

    static boolean verify(String username, String password, String expectedUsername,
                          byte[] salt, byte[] expectedHash) {
        byte[] calculated = derive(password, salt);
        boolean passwordMatches = MessageDigest.isEqual(expectedHash, calculated);
        boolean usernameMatches = expectedUsername != null && expectedUsername.equals(username);
        java.util.Arrays.fill(calculated, (byte) 0);
        return usernameMatches & passwordMatches;
    }
}
