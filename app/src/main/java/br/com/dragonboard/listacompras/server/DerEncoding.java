package br.com.dragonboard.listacompras.server;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;

final class DerEncoding {
    private static final Charset UTF_8 = Charset.forName("UTF-8");
    private static final Charset ASCII = Charset.forName("US-ASCII");

    private DerEncoding() {}

    static byte[] sequence(byte[]... values) {
        return tagged(0x30, concatenate(values));
    }

    static byte[] set(byte[]... values) {
        return tagged(0x31, concatenate(values));
    }

    static byte[] contextConstructed(int tagNumber, byte[] value) {
        return tagged(0xa0 + tagNumber, value);
    }

    static byte[] contextPrimitive(int tagNumber, String value) {
        return tagged(0x80 + tagNumber, value.getBytes(ASCII));
    }

    static byte[] integerZero() {
        return tagged(0x02, new byte[] {0});
    }

    static byte[] utf8(String value) {
        return tagged(0x0c, value.getBytes(UTF_8));
    }

    static byte[] octetString(byte[] value) {
        return tagged(0x04, value);
    }

    static byte[] bitString(byte[] value) {
        byte[] withUnusedBits = new byte[value.length + 1];
        System.arraycopy(value, 0, withUnusedBits, 1, value.length);
        return tagged(0x03, withUnusedBits);
    }

    static byte[] nullValue() {
        return tagged(0x05, new byte[0]);
    }

    static byte[] oid(int... components) {
        if (components.length < 2) throw new IllegalArgumentException("OID incompleto");
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(components[0] * 40 + components[1]);
        for (int index = 2; index < components.length; index++) {
            writeBase128(body, components[index]);
        }
        return tagged(0x06, body.toByteArray());
    }

    private static void writeBase128(ByteArrayOutputStream output, int value) {
        if (value < 0) throw new IllegalArgumentException("Componente OID inválido");
        int groups = 1;
        int remaining = value;
        while ((remaining >>>= 7) != 0) groups++;
        for (int index = groups - 1; index >= 0; index--) {
            int current = (value >>> (index * 7)) & 0x7f;
            output.write(index == 0 ? current : current | 0x80);
        }
    }

    private static byte[] tagged(int tag, byte[] value) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        output.write(tag);
        writeLength(output, value.length);
        output.write(value, 0, value.length);
        return output.toByteArray();
    }

    private static void writeLength(ByteArrayOutputStream output, int length) {
        if (length < 0x80) {
            output.write(length);
            return;
        }
        int bytes = 0;
        int remaining = length;
        while (remaining != 0) {
            bytes++;
            remaining >>>= 8;
        }
        output.write(0x80 | bytes);
        for (int index = bytes - 1; index >= 0; index--) {
            output.write((length >>> (8 * index)) & 0xff);
        }
    }

    private static byte[] concatenate(byte[]... values) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        for (byte[] value : values) output.write(value, 0, value.length);
        return output.toByteArray();
    }
}
