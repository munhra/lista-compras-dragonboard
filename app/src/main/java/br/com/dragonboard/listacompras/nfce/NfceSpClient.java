package br.com.dragonboard.listacompras.nfce;

import org.jsoup.Connection;
import org.jsoup.Jsoup;
import org.conscrypt.Conscrypt;

import java.io.IOException;
import java.net.URL;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.security.GeneralSecurityException;
import java.util.Locale;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLPeerUnverifiedException;
import javax.net.ssl.SSLSocketFactory;

public final class NfceSpClient {
    private static final int TIMEOUT_MS = 20000;
    private static final int MAX_BODY_BYTES = 3 * 1024 * 1024;
    private static final int MAX_REDIRECTS = 3;

    private final NfceSpParser parser;
    private final Transport transport;

    interface Transport {
        Connection.Response execute(URL url) throws IOException;
    }

    public NfceSpClient(NfceSpParser parser) {
        this(parser, new SecureTransport());
    }

    NfceSpClient(NfceSpParser parser, Transport transport) {
        this.parser = parser;
        this.transport = transport;
    }

    public NfceReceipt fetch(NfceSpQrCode qrCode) throws IOException {
        URL current = new URL(qrCode.url);
        for (int redirects = 0; redirects <= MAX_REDIRECTS; redirects++) {
            validateDestination(current);
            Connection.Response response = executeWithRetry(current);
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

    private Connection.Response executeWithRetry(URL url) throws IOException {
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                return transport.execute(url);
            } catch (IOException error) {
                if (attempt == 0 && isTransientConnectionError(error)) continue;
                throw new IOException("Não foi possível estabelecer uma conexão segura com a " +
                        "SEFAZ-SP. Verifique a internet e a data/hora da DragonBoard e tente " +
                        "importar novamente em instantes.", error);
            }
        }
        throw new AssertionError("Tentativas de conexão esgotadas");
    }

    private static boolean isTransientConnectionError(IOException error) {
        // Certificate validation errors must never trigger a weaker connection.
        if (error instanceof SSLHandshakeException || error instanceof SSLPeerUnverifiedException) {
            return false;
        }
        return error instanceof SocketException || error instanceof SocketTimeoutException ||
                error instanceof SSLException;
    }

    private static final class SecureTransport implements Transport {
        private SSLSocketFactory socketFactory;

        private synchronized SSLSocketFactory socketFactory() throws IOException {
            if (socketFactory == null) {
                try {
                    // Scope modern TLS to this client; keep platform certificate/hostname checks.
                    SSLContext context = SSLContext.getInstance("TLS", Conscrypt.newProvider());
                    context.init(null, null, null);
                    socketFactory = context.getSocketFactory();
                } catch (GeneralSecurityException error) {
                    throw new IOException("Não foi possível inicializar a conexão segura", error);
                }
            }
            return socketFactory;
        }

        @Override public Connection.Response execute(URL url) throws IOException {
            return Jsoup.connect(url.toString())
                    .sslSocketFactory(socketFactory())
                    .userAgent("ListaComprasDragonBoard/0.9 NFCe-SP")
                    .timeout(TIMEOUT_MS)
                    .maxBodySize(MAX_BODY_BYTES)
                    .followRedirects(false)
                    .ignoreHttpErrors(true)
                    .execute();
        }
    }

    private void validateDestination(URL url) throws IOException {
        if (!"https".equalsIgnoreCase(url.getProtocol()) ||
                (url.getPort() != -1 && url.getPort() != 443) ||
                url.getUserInfo() != null || !NfceSpQrCode.isAllowedHost(url.getHost())) {
            throw new IOException("A SEFAZ-SP redirecionou para um endereço não permitido");
        }
    }
}
