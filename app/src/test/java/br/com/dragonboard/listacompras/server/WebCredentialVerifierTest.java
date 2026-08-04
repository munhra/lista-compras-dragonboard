package br.com.dragonboard.listacompras.server;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class WebCredentialVerifierTest {
    @Test public void rejectsWrongUsernameOrPassword() {
        byte[] salt = SecurityBytes.fromHex("00112233445566778899aabbccddeeff");
        byte[] hash = WebCredentialVerifier.derive("senha-de-teste", salt);

        assertTrue(WebCredentialVerifier.verify("usuario", "senha-de-teste",
                "usuario", salt, hash));
        assertFalse(WebCredentialVerifier.verify("usuario", "senha-incorreta",
                "usuario", salt, hash));
        assertFalse(WebCredentialVerifier.verify("outro", "senha-de-teste",
                "usuario", salt, hash));
        assertFalse(WebCredentialVerifier.verify(null, null,
                "usuario", salt, hash));
    }
}
