package br.com.dragonboard.listacompras;

public final class GtinValidator {
    private GtinValidator() {
    }

    public static boolean isValid(String value) {
        if (value == null) return false;
        String gtin = value.trim();
        int length = gtin.length();
        if (length != 8 && length != 12 && length != 13 && length != 14) return false;
        for (int index = 0; index < length; index++) {
            if (gtin.charAt(index) < '0' || gtin.charAt(index) > '9') return false;
        }

        int sum = 0;
        int weight = 3;
        for (int index = length - 2; index >= 0; index--) {
            sum += (gtin.charAt(index) - '0') * weight;
            weight = weight == 3 ? 1 : 3;
        }
        int expectedCheckDigit = (10 - (sum % 10)) % 10;
        return expectedCheckDigit == gtin.charAt(length - 1) - '0';
    }

    public static String normalize(String value) {
        if (!isValid(value)) throw new IllegalArgumentException("GTIN inválido");
        return value.trim();
    }
}
