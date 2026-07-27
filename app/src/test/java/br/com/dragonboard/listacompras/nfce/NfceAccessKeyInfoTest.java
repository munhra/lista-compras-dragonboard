package br.com.dragonboard.listacompras.nfce;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public final class NfceAccessKeyInfoTest {
    private static final String KEY =
            "35230847508411006278651150000750211991750420";

    @Test public void extractsSeriesAndReceiptNumber() {
        assertEquals("115", NfceAccessKeyInfo.series(KEY));
        assertEquals("75021", NfceAccessKeyInfo.receiptNumber(KEY));
    }

    @Test public void doesNotExtractFieldsFromInvalidKey() {
        assertNull(NfceAccessKeyInfo.series("123"));
        assertNull(NfceAccessKeyInfo.receiptNumber("123"));
    }
}
