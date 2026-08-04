package br.com.dragonboard.listacompras.server;

import fi.iki.elonen.NanoHTTPD;

public final class HttpRedirectServer extends NanoHTTPD {
    private final HttpsSettings settings;

    public HttpRedirectServer(HttpsSettings settings) {
        super(HttpsConfiguration.HTTP_PORT);
        this.settings = settings;
    }

    @Override public Response serve(IHTTPSession session) {
        String uri = session.getUri();
        if (session.getMethod() != Method.GET && session.getMethod() != Method.HEAD) {
            return secured(newFixedLengthResponse(Response.Status.METHOD_NOT_ALLOWED,
                    "text/plain; charset=utf-8", "Método não permitido"));
        }
        String baseUrl = HttpsConfiguration.publicBaseUrl(settings.hostname());
        if ("/health".equals(uri)) {
            return secured(newFixedLengthResponse(Response.Status.OK,
                    "application/json; charset=utf-8",
                    "{\"status\":\"redirect\",\"https\":" +
                            (baseUrl == null ? "null" : "\"" + baseUrl + "\"") + "}"));
        }
        if (baseUrl == null) {
            return secured(newFixedLengthResponse(Response.Status.SERVICE_UNAVAILABLE,
                    "text/plain; charset=utf-8", "HTTPS ainda não configurado"));
        }
        String query = session.getQueryParameterString();
        String destination = baseUrl + uri +
                (query == null || query.length() == 0 ? "" : "?" + query);
        Response response = newFixedLengthResponse(Response.Status.TEMPORARY_REDIRECT,
                "text/plain; charset=utf-8", "Use HTTPS");
        response.addHeader("Location", destination);
        response.addHeader("Cache-Control", "no-store");
        return secured(response);
    }

    private Response secured(Response response) {
        response.addHeader("X-Content-Type-Options", "nosniff");
        response.addHeader("Referrer-Policy", "no-referrer");
        return response;
    }
}
