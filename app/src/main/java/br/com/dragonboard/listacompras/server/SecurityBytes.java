package br.com.dragonboard.listacompras.server;

final class SecurityBytes {
    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private SecurityBytes() {
    }

    static String toHex(byte[] bytes) {
        char[] result = new char[bytes.length * 2];
        for (int index = 0; index < bytes.length; index++) {
            int value = bytes[index] & 0xff;
            result[index * 2] = HEX[value >>> 4];
            result[index * 2 + 1] = HEX[value & 0x0f];
        }
        return new String(result);
    }

    static byte[] fromHex(String value) {
        if (value == null || (value.length() & 1) != 0) {
            throw new IllegalArgumentException("Valor hexadecimal inválido");
        }
        byte[] result = new byte[value.length() / 2];
        for (int index = 0; index < value.length(); index += 2) {
            int high = Character.digit(value.charAt(index), 16);
            int low = Character.digit(value.charAt(index + 1), 16);
            if (high < 0 || low < 0) {
                throw new IllegalArgumentException("Valor hexadecimal inválido");
            }
            result[index / 2] = (byte) ((high << 4) | low);
        }
        return result;
    }
}
