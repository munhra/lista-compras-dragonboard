package br.com.dragonboard.listacompras.server;

final class HttpsStartupPolicy {
    static final long INITIAL_CHECK_SECONDS = 2L;
    static final long CLOCK_RETRY_SECONDS = 15L;
    static final long PROVISIONING_RETRY_SECONDS = 60L;
    static final long MAINTENANCE_CHECK_SECONDS = 30L * 60L;

    // A DragonBoard não possui RTC confiável e pode iniciar próxima de 1970.
    private static final long FIRST_REASONABLE_TIME_MILLIS = 1577836800000L;

    private HttpsStartupPolicy() {
    }

    static boolean hasSynchronizedClock(long nowMillis) {
        return nowMillis >= FIRST_REASONABLE_TIME_MILLIS;
    }

    static boolean shouldStartServer(boolean certificateUsable, boolean serverRunning) {
        return certificateUsable && !serverRunning;
    }

    static long nextCheckDelaySeconds(boolean configured, boolean clockSynchronized,
                                      boolean serverRunning) {
        if (!configured || serverRunning) return MAINTENANCE_CHECK_SECONDS;
        return clockSynchronized ? PROVISIONING_RETRY_SECONDS : CLOCK_RETRY_SECONDS;
    }
}
