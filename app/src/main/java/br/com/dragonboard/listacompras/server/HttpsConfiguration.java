package br.com.dragonboard.listacompras.server;

public final class HttpsConfiguration {
    public static final int HTTP_PORT = 8080;
    public static final int HTTPS_PORT = 8443;
    public static final int PUBLIC_HTTPS_PORT = 10443;
    public static final String ACME_DIRECTORY =
            "https://acme-v02.api.letsencrypt.org/directory";

    private HttpsConfiguration() {}

    public static String publicBaseUrl(String hostname) {
        return hostname == null ? null : "https://" + hostname + ":" +
                PUBLIC_HTTPS_PORT;
    }
}
