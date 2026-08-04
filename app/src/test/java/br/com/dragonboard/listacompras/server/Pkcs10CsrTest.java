package br.com.dragonboard.listacompras.server;

import org.junit.Test;

import java.nio.charset.Charset;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public final class Pkcs10CsrTest {
    @Test public void createsSignedRequestWithHostnameAndDomainPublicKey() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair keyPair = generator.generateKeyPair();

        byte[] csr = Pkcs10Csr.create("munhra-compras.ddns.net", keyPair);
        DerElement outer = element(csr, 0);
        assertEquals(0x30, outer.tag);
        assertEquals(csr.length, outer.end);

        DerElement requestInfo = element(csr, outer.contentStart);
        DerElement algorithm = element(csr, requestInfo.end);
        DerElement signatureBits = element(csr, algorithm.end);
        assertEquals(0x03, signatureBits.tag);
        assertEquals(0, csr[signatureBits.contentStart]);

        Signature verifier = Signature.getInstance("SHA256withRSA");
        verifier.initVerify(keyPair.getPublic());
        verifier.update(csr, requestInfo.start, requestInfo.end - requestInfo.start);
        assertTrue(verifier.verify(csr, signatureBits.contentStart + 1,
                signatureBits.end - signatureBits.contentStart - 1));

        byte[] requestInfoBytes = slice(csr, requestInfo.start, requestInfo.end);
        assertTrue(contains(requestInfoBytes,
                "munhra-compras.ddns.net".getBytes(Charset.forName("US-ASCII"))));
        assertTrue(contains(requestInfoBytes, keyPair.getPublic().getEncoded()));
    }

    private static DerElement element(byte[] encoded, int start) {
        int lengthByte = encoded[start + 1] & 0xff;
        int contentStart;
        int length;
        if ((lengthByte & 0x80) == 0) {
            contentStart = start + 2;
            length = lengthByte;
        } else {
            int count = lengthByte & 0x7f;
            contentStart = start + 2 + count;
            length = 0;
            for (int index = 0; index < count; index++) {
                length = (length << 8) | (encoded[start + 2 + index] & 0xff);
            }
        }
        return new DerElement(encoded[start] & 0xff, start, contentStart,
                contentStart + length);
    }

    private static byte[] slice(byte[] value, int start, int end) {
        byte[] result = new byte[end - start];
        System.arraycopy(value, start, result, 0, result.length);
        return result;
    }

    private static boolean contains(byte[] value, byte[] expected) {
        outer: for (int start = 0; start <= value.length - expected.length; start++) {
            for (int index = 0; index < expected.length; index++) {
                if (value[start + index] != expected[index]) continue outer;
            }
            return true;
        }
        return false;
    }

    private static final class DerElement {
        final int tag;
        final int start;
        final int contentStart;
        final int end;

        DerElement(int tag, int start, int contentStart, int end) {
            this.tag = tag;
            this.start = start;
            this.contentStart = contentStart;
            this.end = end;
        }
    }
}
