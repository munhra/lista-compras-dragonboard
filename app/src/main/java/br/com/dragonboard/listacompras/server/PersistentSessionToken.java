package br.com.dragonboard.listacompras.server;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

final class PersistentSessionToken {
    static final long DURATION_MILLIS = 365L * 24L * 60L * 60L * 1000L;

    private static final long CLOCK_TOLERANCE_MILLIS = 5L * 60L * 1000L;
    private final byte[] secret;
    private final SecureRandom random;

    PersistentSessionToken(byte[] secret) {
        this(secret, new SecureRandom());
    }

    PersistentSessionToken(byte[] secret, SecureRandom random) {
        if (secret == null || secret.length < 32) {
            throw new IllegalArgumentException("Chave de sessão inválida");
        }
        this.secret = secret.clone();
        this.random = random;
    }

    String issue(long now) {
        byte[] nonce = new byte[16];
        random.nextBytes(nonce);
        String payload = Long.toHexString(now + DURATION_MILLIS) + "." +
                SecurityBytes.toHex(nonce);
        return payload + "." + SecurityBytes.toHex(sign(payload));
    }

    boolean isValid(String token, long now) {
        if (token == null || token.length() > 256) return false;
        String[] parts = token.split("\\.", -1);
        if (parts.length != 3 || parts[1].length() != 32 || parts[2].length() != 64) {
            return false;
        }
        long expiresAt;
        try {
            expiresAt = Long.parseLong(parts[0], 16);
            SecurityBytes.fromHex(parts[1]);
            byte[] suppliedSignature = SecurityBytes.fromHex(parts[2]);
            String payload = parts[0] + "." + parts[1];
            if (!MessageDigest.isEqual(sign(payload), suppliedSignature)) return false;
        } catch (IllegalArgumentException error) {
            return false;
        }
        return expiresAt >= now &&
                expiresAt <= now + DURATION_MILLIS + CLOCK_TOLERANCE_MILLIS;
    }

    private byte[] sign(String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException error) {
            throw new IllegalStateException("HMAC indisponível", error);
        }
    }
}
