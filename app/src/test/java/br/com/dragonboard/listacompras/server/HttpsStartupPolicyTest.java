package br.com.dragonboard.listacompras.server;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class HttpsStartupPolicyTest {
    @Test public void clockBefore2020IsNotReady() {
        assertFalse(HttpsStartupPolicy.hasSynchronizedClock(0L));
        assertFalse(HttpsStartupPolicy.hasSynchronizedClock(1577836799999L));
        assertTrue(HttpsStartupPolicy.hasSynchronizedClock(1577836800000L));
    }

    @Test public void startsStoredCertificateAfterClockSynchronization() {
        assertTrue(HttpsStartupPolicy.shouldStartServer(true, false));
        assertFalse(HttpsStartupPolicy.shouldStartServer(false, false));
        assertFalse(HttpsStartupPolicy.shouldStartServer(true, true));
    }

    @Test public void retriesQuicklyUntilHttpsIsRunning() {
        assertEquals(15L, HttpsStartupPolicy.nextCheckDelaySeconds(true, false, false));
        assertEquals(60L, HttpsStartupPolicy.nextCheckDelaySeconds(true, true, false));
        assertEquals(1800L, HttpsStartupPolicy.nextCheckDelaySeconds(true, true, true));
        assertEquals(1800L, HttpsStartupPolicy.nextCheckDelaySeconds(false, false, false));
    }
}
