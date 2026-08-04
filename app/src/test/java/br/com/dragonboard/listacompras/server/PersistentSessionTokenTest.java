package br.com.dragonboard.listacompras.server;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class PersistentSessionTokenTest {
    private static final long NOW = 1785772800000L;

    @Test public void issuedTokenSurvivesUntilItsExpiration() {
        PersistentSessionToken codec = new PersistentSessionToken(secret(7));
        String token = codec.issue(NOW);

        assertTrue(codec.isValid(token, NOW));
        assertTrue(codec.isValid(token,
                NOW + PersistentSessionToken.DURATION_MILLIS - 1L));
        assertFalse(codec.isValid(token,
                NOW + PersistentSessionToken.DURATION_MILLIS + 1L));
    }

    @Test public void rejectsTamperingAndAnotherInstallationSecret() {
        PersistentSessionToken codec = new PersistentSessionToken(secret(11));
        String token = codec.issue(NOW);
        char replacement = token.charAt(token.length() - 1) == 'a' ? 'b' : 'a';
        String tampered = token.substring(0, token.length() - 1) + replacement;

        assertFalse(codec.isValid(tampered, NOW));
        assertFalse(new PersistentSessionToken(secret(12)).isValid(token, NOW));
        assertFalse(codec.isValid("inválido", NOW));
    }

    private byte[] secret(int seed) {
        byte[] result = new byte[32];
        for (int index = 0; index < result.length; index++) {
            result[index] = (byte) (seed + index);
        }
        return result;
    }
}
