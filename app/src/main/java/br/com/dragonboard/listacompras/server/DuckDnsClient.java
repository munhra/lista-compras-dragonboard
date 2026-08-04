package br.com.dragonboard.listacompras.server;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.Charset;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLSocketFactory;

final class DuckDnsClient {
    private static final Charset UTF_8 = Charset.forName("UTF-8");
    private final String subdomain;
    private final String token;
    private final SSLSocketFactory socketFactory;

    DuckDnsClient(HttpsSettings settings, SSLSocketFactory socketFactory) {
        subdomain = settings.subdomain();
        token = settings.token();
        this.socketFactory = socketFactory;
        if (subdomain == null || token == null) {
            throw new IllegalStateException("DuckDNS ainda não configurado");
        }
    }

    void updateIp() throws IOException {
        update("&ip=&verbose=true");
    }

    void setTxt(String value) throws IOException {
        update("&txt=" + encode(value) + "&verbose=true");
    }

    void clearTxt() throws IOException {
        update("&txt=&clear=true");
    }

    private void update(String suffix) throws IOException {
        String address = "https://www.duckdns.org/update?domains=" +
                encode(subdomain) + "&token=" + encode(token) + suffix;
        HttpsURLConnection connection = (HttpsURLConnection) new URL(address).openConnection();
        connection.setSSLSocketFactory(socketFactory);
        connection.setConnectTimeout(20_000);
        connection.setReadTimeout(20_000);
        connection.setRequestMethod("GET");
        connection.setRequestProperty("User-Agent", "ListaComprasDragonBoard/0.8 DuckDNS");
        int status = connection.getResponseCode();
        InputStream input = status >= 400 ? connection.getErrorStream() :
                connection.getInputStream();
        String response = input == null ? "" : read(input);
        if (input != null) input.close();
        if (status != 200 || !response.trim().startsWith("OK")) {
            throw new IOException("DuckDNS recusou a atualização solicitada");
        }
    }

    private String read(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[512];
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (output.size() + count > 4096) {
                throw new IOException("Resposta DuckDNS excedeu o limite");
            }
            output.write(buffer, 0, count);
        }
        return new String(output.toByteArray(), UTF_8);
    }

    private String encode(String value) throws IOException {
        return URLEncoder.encode(value, "UTF-8");
    }
}
