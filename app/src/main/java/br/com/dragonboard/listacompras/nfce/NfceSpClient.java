package br.com.dragonboard.listacompras.nfce;

import org.jsoup.Connection;
import org.jsoup.Jsoup;

import java.io.IOException;
import java.net.URL;
import java.util.Locale;

public final class NfceSpClient {
    private static final int TIMEOUT_MS = 20000;
    private static final int MAX_BODY_BYTES = 3 * 1024 * 1024;
    private static final int MAX_REDIRECTS = 3;

    private final NfceSpParser parser;

    public NfceSpClient(NfceSpParser parser) {
        this.parser = parser;
    }

    public NfceReceipt fetch(NfceSpQrCode qrCode) throws IOException {
        URL current = new URL(qrCode.url);
        for (int redirects = 0; redirects <= MAX_REDIRECTS; redirects++) {
            validateDestination(current);
            Connection.Response response = Jsoup.connect(current.toString())
                    .userAgent("ListaComprasDragonBoard/0.4 NFCe-SP")
                    .timeout(TIMEOUT_MS)
                    .maxBodySize(MAX_BODY_BYTES)
                    .followRedirects(false)
                    .ignoreHttpErrors(true)
                    .execute();
            int status = response.statusCode();
            if (status >= 300 && status < 400) {
                String location = response.header("Location");
                if (location == null || location.length() == 0) {
                    throw new IOException("Redirecionamento inválido da SEFAZ-SP");
                }
                current = new URL(current, location);
                continue;
            }
            if (status != 200) {
                throw new IOException("SEFAZ-SP respondeu HTTP " + status);
            }
            String contentType = response.contentType();
            if (contentType == null ||
                    !contentType.toLowerCase(Locale.US).contains("text/html")) {
                throw new IOException("Resposta inesperada da SEFAZ-SP");
            }
            return parser.parse(response.body(), qrCode.accessKey);
        }
        throw new IOException("Muitos redirecionamentos na consulta da SEFAZ-SP");
    }

    private void validateDestination(URL url) throws IOException {
        if (!"https".equalsIgnoreCase(url.getProtocol()) ||
                (url.getPort() != -1 && url.getPort() != 443) ||
                url.getUserInfo() != null || !NfceSpQrCode.isAllowedHost(url.getHost())) {
            throw new IOException("A SEFAZ-SP redirecionou para um endereço não permitido");
        }
    }
}
