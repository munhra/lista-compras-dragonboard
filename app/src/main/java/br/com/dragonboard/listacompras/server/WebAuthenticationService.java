package br.com.dragonboard.listacompras.server;

import android.content.Context;
import android.content.SharedPreferences;

import java.security.SecureRandom;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

public final class WebAuthenticationService {
    public static final String COOKIE_NAME = "dragonboard_session";
    public static final int SESSION_MAX_AGE_SECONDS = 365 * 24 * 60 * 60;

    private static final String PREFERENCES = "web_authentication";
    private static final String SESSION_SECRET = "session_secret";
    private static final int MAX_FAILURES = 5;
    private static final long FAILURE_WINDOW_MILLIS = 15L * 60L * 1000L;
    private static final long BLOCK_DURATION_MILLIS = 15L * 60L * 1000L;
    private static final int MAX_TRACKED_ADDRESSES = 128;

    private final PersistentSessionToken sessionToken;
    private final HttpsSettings settings;
    private final Map<String, LoginAttempts> attempts =
            new HashMap<String, LoginAttempts>();

    public WebAuthenticationService(Context context, HttpsSettings settings) {
        SharedPreferences preferences = context.getApplicationContext()
                .getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
        sessionToken = new PersistentSessionToken(loadOrCreateSecret(preferences));
        this.settings = settings;
    }

    public String username() {
        return settings.webUsername();
    }

    public synchronized LoginResult login(String username, String password,
                                          String remoteAddress, long now) {
        String address = normalizedAddress(remoteAddress);
        LoginAttempts current = attempts.get(address);
        if (current != null && current.blockedUntil > now) {
            return LoginResult.blocked(current.blockedUntil - now);
        }
        if (current != null && now - current.firstFailureAt > FAILURE_WINDOW_MILLIS) {
            attempts.remove(address);
            current = null;
        }
        if (settings.verifyWebCredentials(username, password)) {
            attempts.remove(address);
            return LoginResult.success(sessionToken.issue(now));
        }
        if (current == null) {
            pruneAttempts(now);
            current = new LoginAttempts(now);
            attempts.put(address, current);
        }
        current.failures++;
        if (current.failures >= MAX_FAILURES) {
            current.blockedUntil = now + BLOCK_DURATION_MILLIS;
            return LoginResult.blocked(BLOCK_DURATION_MILLIS);
        }
        return LoginResult.invalid();
    }

    public boolean isAuthenticated(String token, long now) {
        return sessionToken.isValid(token, now);
    }

    private void pruneAttempts(long now) {
        Iterator<Map.Entry<String, LoginAttempts>> iterator = attempts.entrySet().iterator();
        while (iterator.hasNext()) {
            LoginAttempts value = iterator.next().getValue();
            if (now - value.firstFailureAt > FAILURE_WINDOW_MILLIS &&
                    value.blockedUntil <= now) {
                iterator.remove();
            }
        }
        if (attempts.size() >= MAX_TRACKED_ADDRESSES) attempts.clear();
    }

    private byte[] loadOrCreateSecret(SharedPreferences preferences) {
        String stored = preferences.getString(SESSION_SECRET, null);
        if (stored != null) {
            try {
                byte[] decoded = SecurityBytes.fromHex(stored);
                if (decoded.length >= 32) return decoded;
            } catch (IllegalArgumentException ignored) {
                // Substitui uma preferência inválida por uma chave nova.
            }
        }
        byte[] generated = new byte[32];
        new SecureRandom().nextBytes(generated);
        if (!preferences.edit().putString(SESSION_SECRET,
                SecurityBytes.toHex(generated)).commit()) {
            throw new IllegalStateException("Não foi possível guardar a chave de sessão");
        }
        return generated;
    }

    private String normalizedAddress(String remoteAddress) {
        return remoteAddress == null || remoteAddress.trim().length() == 0 ?
                "unknown" : remoteAddress.trim();
    }

    private static final class LoginAttempts {
        final long firstFailureAt;
        int failures;
        long blockedUntil;

        LoginAttempts(long firstFailureAt) {
            this.firstFailureAt = firstFailureAt;
        }
    }

    public static final class LoginResult {
        public final boolean authenticated;
        public final String token;
        public final long retryAfterMillis;

        private LoginResult(boolean authenticated, String token, long retryAfterMillis) {
            this.authenticated = authenticated;
            this.token = token;
            this.retryAfterMillis = retryAfterMillis;
        }

        static LoginResult success(String token) {
            return new LoginResult(true, token, 0L);
        }

        static LoginResult invalid() {
            return new LoginResult(false, null, 0L);
        }

        static LoginResult blocked(long retryAfterMillis) {
            return new LoginResult(false, null, Math.max(1L, retryAfterMillis));
        }
    }
}
