package br.com.dragonboard.listacompras.server;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class DnsTxtResolverTest {
    @Test public void readsTxtAnswerWithCompressedName() throws Exception {
        String hostname = "_acme-challenge.munhra-compras.duckdns.org";
        String value = "dns-proof-value";
        byte[] response = response(hostname, value, 0x4a2b);
        DnsTxtResolver resolver = new DnsTxtResolver();

        assertTrue(resolver.responseContains(response, response.length, 0x4a2b, value));
        assertFalse(resolver.responseContains(response, response.length, 0x4a2b, "other"));
    }

    private byte[] response(String hostname, String value, int identifier) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        writeShort(output, identifier);
        writeShort(output, 0x8180);
        writeShort(output, 1);
        writeShort(output, 1);
        writeShort(output, 0);
        writeShort(output, 0);
        for (String label : hostname.split("\\.")) {
            byte[] encoded = label.getBytes(Charset.forName("US-ASCII"));
            output.write(encoded.length);
            output.write(encoded);
        }
        output.write(0);
        writeShort(output, 16);
        writeShort(output, 1);
        output.write(0xc0);
        output.write(0x0c);
        writeShort(output, 16);
        writeShort(output, 1);
        output.write(new byte[] {0, 0, 0, 60});
        byte[] txt = value.getBytes(Charset.forName("US-ASCII"));
        writeShort(output, txt.length + 1);
        output.write(txt.length);
        output.write(txt);
        return output.toByteArray();
    }

    private void writeShort(ByteArrayOutputStream output, int value) {
        output.write((value >>> 8) & 0xff);
        output.write(value & 0xff);
    }
}
