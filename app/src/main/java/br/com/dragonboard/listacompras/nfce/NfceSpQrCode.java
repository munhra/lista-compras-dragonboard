package br.com.dragonboard.listacompras.nfce;

import java.io.UnsupportedEncodingException;
import java.net.URL;
import java.net.URLDecoder;
import java.util.Locale;

public final class NfceSpQrCode {
    private static final String HOST = "nfce.fazenda.sp.gov.br";

    public final String url;
    public final String accessKey;
    public final int qrVersion;

    private NfceSpQrCode(String url, String accessKey, int qrVersion) {
        this.url = url;
        this.accessKey = accessKey;
        this.qrVersion = qrVersion;
    }

    public static NfceSpQrCode parse(String value) {
        if (value == null || value.trim().length() == 0) {
            throw new IllegalArgumentException("QR Code vazio");
        }
        try {
            URL url = new URL(value.trim());
            if (!"https".equalsIgnoreCase(url.getProtocol()) ||
                    (url.getPort() != -1 && url.getPort() != 443) ||
                    url.getUserInfo() != null || !isAllowedHost(url.getHost())) {
                throw new IllegalArgumentException("Use uma URL oficial HTTPS da NFC-e de São Paulo");
            }
            String path = url.getPath() == null ? "" :
                    url.getPath().toLowerCase(Locale.US);
            if (!"/qrcode".equals(path) &&
                    !"/nfceconsultapublica/paginas/consultaqrcode.aspx".equals(path)) {
                throw new IllegalArgumentException("URL de consulta NFC-e paulista inválida");
            }
            String payload = queryParameter(url.getQuery(), "p");
            if (payload == null) throw new IllegalArgumentException("Parâmetro p ausente no QR Code");
            String[] parts = payload.split("\\|", -1);
            if (parts.length < 3) throw new IllegalArgumentException("QR Code NFC-e incompleto");
            String accessKey = parts[0];
            if (!isValidAccessKey(accessKey) || !accessKey.startsWith("35") ||
                    !"65".equals(accessKey.substring(20, 22))) {
                throw new IllegalArgumentException("Chave de acesso não é uma NFC-e válida de São Paulo");
            }
            int version = parseDigit(parts[1], "Versão do QR Code inválida");
            if (version != 2 && version != 3) {
                throw new IllegalArgumentException("Versão do QR Code não suportada");
            }
            if (!"1".equals(parts[2])) {
                throw new IllegalArgumentException("Somente NFC-e de produção pode ser importada");
            }
            return new NfceSpQrCode(value.trim(), accessKey, version);
        } catch (IllegalArgumentException error) {
            throw error;
        } catch (Exception error) {
            throw new IllegalArgumentException("Conteúdo do QR Code inválido", error);
        }
    }

    public static boolean isAllowedHost(String host) {
        if (host == null) return false;
        String normalized = host.toLowerCase(Locale.US);
        return HOST.equals(normalized) || ("www." + HOST).equals(normalized);
    }

    public static boolean isValidAccessKey(String value) {
        if (value == null || value.length() != 44) return false;
        for (int index = 0; index < value.length(); index++) {
            if (value.charAt(index) < '0' || value.charAt(index) > '9') return false;
        }
        int sum = 0;
        int weight = 2;
        for (int index = 42; index >= 0; index--) {
            sum += (value.charAt(index) - '0') * weight;
            weight = weight == 9 ? 2 : weight + 1;
        }
        int digit = 11 - (sum % 11);
        if (digit >= 10) digit = 0;
        return digit == value.charAt(43) - '0';
    }

    private static String queryParameter(String query, String name)
            throws UnsupportedEncodingException {
        if (query == null) return null;
        for (String pair : query.split("&")) {
            int separator = pair.indexOf('=');
            String key = separator < 0 ? pair : pair.substring(0, separator);
            if (name.equals(URLDecoder.decode(key, "UTF-8"))) {
                String rawValue = separator < 0 ? "" : pair.substring(separator + 1);
                return URLDecoder.decode(rawValue, "UTF-8");
            }
        }
        return null;
    }

    private static int parseDigit(String value, String message) {
        if (value == null || value.length() != 1 ||
                value.charAt(0) < '0' || value.charAt(0) > '9') {
            throw new IllegalArgumentException(message);
        }
        return value.charAt(0) - '0';
    }
}
