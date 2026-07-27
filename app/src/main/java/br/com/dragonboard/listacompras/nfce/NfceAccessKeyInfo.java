package br.com.dragonboard.listacompras.nfce;

public final class NfceAccessKeyInfo {
    private NfceAccessKeyInfo() { }

    public static String series(String accessKey) {
        return field(accessKey, 22, 25);
    }

    public static String receiptNumber(String accessKey) {
        return field(accessKey, 25, 34);
    }

    private static String field(String accessKey, int start, int end) {
        if (!NfceSpQrCode.isValidAccessKey(accessKey)) return null;
        String value = accessKey.substring(start, end);
        int firstSignificant = 0;
        while (firstSignificant < value.length() - 1 &&
                value.charAt(firstSignificant) == '0') {
            firstSignificant++;
        }
        return value.substring(firstSignificant);
    }
}
