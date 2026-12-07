package br.com.dragonboard.listacompras.nfce;

import org.jsoup.Connection;
import org.junit.Test;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.net.SocketException;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLHandshakeException;

import static org.junit.Assert.*;

public final class NfceSpClientTest {
    private static final NfceSpQrCode QR = NfceSpQrCode.parse(
            "https://www.nfce.fazenda.sp.gov.br/qrcode?p=" +
            "35230847508411006278651150000750211991750420%7C3%7C1");

    @Test public void retriesResetThenProcessesResponse() {
        int[] calls = {0};
        NfceSpClient client = client(url -> {
            if (calls[0]++ == 0) throw new SocketException("Connection reset by peer");
            return response(503, null);
        });
        assertEquals("SEFAZ-SP respondeu HTTP 503", failure(client).getMessage());
        assertEquals(2, calls[0]);
    }

    @Test public void limitsRetriesAndPreservesSslCauseWithReadableMessage() {
        int[] calls = {0};
        SSLException cause = new SSLException("Read error: ssl=0x123 I/O error during system call");
        IOException error = failure(client(url -> { calls[0]++; throw cause; }));
        assertEquals(2, calls[0]);
        assertSame(cause, error.getCause());
        assertTrue(error.getMessage().contains("SEFAZ-SP"));
        assertFalse(error.getMessage().contains("ssl=0x"));
    }

    @Test public void doesNotRetryCertificateFailures() {
        int[] calls = {0};
        SSLHandshakeException cause = new SSLHandshakeException("Certificate rejected");
        IOException error = failure(client(url -> { calls[0]++; throw cause; }));
        assertEquals(1, calls[0]);
        assertSame(cause, error.getCause());
    }

    @Test public void validatesRedirectBeforeConnecting() {
        for (String destination : new String[]{"http://nfce.fazenda.sp.gov.br/qrcode",
                "https://example.com/", "https://nfce.fazenda.sp.gov.br:444/"}) {
            int[] calls = {0};
            IOException error = failure(client(url -> {
                calls[0]++;
                return response(302, destination);
            }));
            assertEquals(1, calls[0]);
            assertTrue(error.getMessage().contains("não permitido"));
        }
    }

    @Test public void doesNotRetryGenericIoFailures() {
        int[] calls = {0};
        failure(client(url -> { calls[0]++; throw new IOException("failure"); }));
        assertEquals(1, calls[0]);
    }

    private static NfceSpClient client(NfceSpClient.Transport transport) {
        return new NfceSpClient(new NfceSpParser(), transport);
    }

    private static IOException failure(NfceSpClient client) {
        try {
            client.fetch(QR);
            throw new AssertionError("Expected failure");
        } catch (IOException error) {
            return error;
        }
    }

    private static Connection.Response response(int status, String location) {
        return (Connection.Response) Proxy.newProxyInstance(
                Connection.Response.class.getClassLoader(), new Class<?>[]{Connection.Response.class},
                (proxy, method, args) -> {
                    if ("statusCode".equals(method.getName())) return status;
                    if ("header".equals(method.getName())) return location;
                    throw new AssertionError("Unexpected call: " + method.getName());
                });
    }
}
