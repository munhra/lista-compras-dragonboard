package br.com.dragonboard.listacompras;

import java.util.Locale;

/** Normaliza somente aliases de unidade cuja equivalencia e conhecida. */
public final class UnitNormalizer {
    public static final String DEFAULT_UNIT = "UN";
    public static final String MISSING_REPORT_UNIT = "sem unidade";

    private UnitNormalizer() { }

    public static String normalize(String value) {
        if (isBlank(value)) return DEFAULT_UNIT;
        return normalizeNonBlank(value);
    }

    public static String normalizeForReport(String value) {
        if (isBlank(value)) return MISSING_REPORT_UNIT;
        return normalizeNonBlank(value);
    }

    private static String normalizeNonBlank(String value) {
        String upper = value.trim().toUpperCase(Locale.ROOT);
        if ("UN0001".equals(upper)) return "UN";
        if ("KG0001".equals(upper)) return "KG";
        return upper;
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().length() == 0;
    }
}
