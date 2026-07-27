package br.com.dragonboard.listacompras;

import java.util.Locale;

public final class ShoppingItemCode {
    public static final int MAX_PRINTED_ITEMS = 50;
    private static final String PREFIX = "SHOP:";

    private ShoppingItemCode() {
    }

    public static String forPosition(int position) {
        if (position < 1 || position > MAX_PRINTED_ITEMS) {
            throw new IllegalArgumentException("Posição deve estar entre 1 e " +
                    MAX_PRINTED_ITEMS);
        }
        return String.format(Locale.US, PREFIX + "%03d", position);
    }

    public static boolean isValid(String code) {
        if (code == null || code.length() != 8 || !code.startsWith(PREFIX)) return false;
        for (int index = PREFIX.length(); index < code.length(); index++) {
            char digit = code.charAt(index);
            if (digit < '0' || digit > '9') return false;
        }
        int position = Integer.parseInt(code.substring(PREFIX.length()));
        return position >= 1 && position <= MAX_PRINTED_ITEMS;
    }
}
