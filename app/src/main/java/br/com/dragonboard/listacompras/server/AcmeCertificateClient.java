package br.com.dragonboard.listacompras.server;

import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.Charset;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.MessageDigest;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLSocketFactory;

public final class AcmeCertificateClient {
    private static final Charset UTF_8 = Charset.forName("UTF-8");
    private static final int CONNECT_TIMEOUT_MILLIS = 20_000;
    private static final int READ_TIMEOUT_MILLIS = 30_000;
    private static final int MAX_POLLS = 60;
    private static final long POLL_INTERVAL_MILLIS = 2_000L;

    private final HttpsCertificateStore certificateStore;
    private final HttpsSettings settings;
    private final DuckDnsClient duckDns;
    private final DnsTxtResolver txtResolver = new DnsTxtResolver();
    private final SSLSocketFactory acmeSocketFactory;

    public AcmeCertificateClient(HttpsCertificateStore certificateStore,
                                 HttpsSettings settings)
            throws GeneralSecurityException, IOException {
        this.certificateStore = certificateStore;
        this.settings = settings;
        acmeSocketFactory = certificateStore.acmeSocketFactory();
        duckDns = new DuckDnsClient(settings, acmeSocketFactory);
    }

    public void issue() throws IOException, GeneralSecurityException, JSONException,
            InterruptedException {
        String hostname = settings.hostname();
        if (hostname == null) throw new IOException("DuckDNS ainda não configurado");
        duckDns.updateIp();
        JSONObject directory = getJson(HttpsConfiguration.ACME_DIRECTORY);
        String newNonceUrl = directory.getString("newNonce");
        String newAccountUrl = directory.getString("newAccount");
        String newOrderUrl = directory.getString("newOrder");
        KeyPair accountKey = certificateStore.accountKeyPair();

        JSONObject accountPayload = new JSONObject();
        accountPayload.put("termsOfServiceAgreed", true);
        HttpResponse account = signedPost(newAccountUrl, accountPayload.toString(),
                accountKey, null, newNonceUrl);
        requireSuccess(account, "criar a conta ACME");
        String accountUrl = account.location;
        if (accountUrl == null || accountUrl.length() == 0) {
            throw new IOException("A autoridade ACME não informou a conta criada");
        }

        JSONObject identifier = new JSONObject();
        identifier.put("type", "dns");
        identifier.put("value", hostname);
        JSONObject orderPayload = new JSONObject();
        orderPayload.put("identifiers", new JSONArray().put(identifier));
        HttpResponse orderResponse = signedPost(newOrderUrl, orderPayload.toString(),
                accountKey, accountUrl, newNonceUrl);
        requireSuccess(orderResponse, "criar o pedido do certificado");
        if (orderResponse.location == null) {
            throw new IOException("A autoridade ACME não informou o pedido criado");
        }
        String orderUrl = orderResponse.location;
        JSONObject order = orderResponse.json();
        JSONArray authorizations = order.getJSONArray("authorizations");
        for (int index = 0; index < authorizations.length(); index++) {
            authorize(authorizations.getString(index), accountKey, accountUrl, newNonceUrl);
        }

        order = pollOrderReady(orderUrl, accountKey, accountUrl, newNonceUrl);
        KeyPair domainKey = certificateStore.domainKeyPair();
        byte[] csr = Pkcs10Csr.create(hostname, domainKey);
        JSONObject finalizePayload = new JSONObject();
        finalizePayload.put("csr", base64Url(csr));
        HttpResponse finalized = signedPost(order.getString("finalize"),
                finalizePayload.toString(), accountKey, accountUrl, newNonceUrl);
        requireSuccess(finalized, "finalizar o pedido do certificado");

        JSONObject validOrder = pollOrderValid(orderUrl, accountKey, accountUrl,
                newNonceUrl);
        HttpResponse certificate = signedPost(validOrder.getString("certificate"), "",
                accountKey, accountUrl, newNonceUrl);
        requireSuccess(certificate, "baixar o certificado emitido");
        certificateStore.saveCertificateChain(certificate.body, hostname);
    }

    private void authorize(String authorizationUrl, KeyPair accountKey,
                           String accountUrl, String newNonceUrl)
            throws IOException, GeneralSecurityException, JSONException,
            InterruptedException {
        HttpResponse authorizationResponse = signedPost(authorizationUrl, "", accountKey,
                accountUrl, newNonceUrl);
        requireSuccess(authorizationResponse, "consultar a validação do domínio");
        JSONObject authorization = authorizationResponse.json();
        if ("valid".equals(authorization.optString("status"))) return;

        JSONObject dnsChallenge = null;
        JSONArray challenges = authorization.getJSONArray("challenges");
        for (int index = 0; index < challenges.length(); index++) {
            JSONObject candidate = challenges.getJSONObject(index);
            if ("dns-01".equals(candidate.optString("type"))) {
                dnsChallenge = candidate;
                break;
            }
        }
        if (dnsChallenge == null) {
            throw new IOException("A autoridade ACME não ofereceu o desafio DNS-01");
        }
        String token = dnsChallenge.getString("token");
        String authorizationValue = token + "." + accountThumbprint(accountKey);
        String txtValue = base64Url(MessageDigest.getInstance("SHA-256")
                .digest(authorizationValue.getBytes(UTF_8)));
        String txtHostname = "_acme-challenge." + settings.hostname();
        boolean published = false;
        try {
            duckDns.setTxt(txtValue);
            published = true;
            waitForTxt(txtHostname, txtValue);
            HttpResponse triggered = signedPost(dnsChallenge.getString("url"), "{}",
                    accountKey, accountUrl, newNonceUrl);
            requireSuccess(triggered, "iniciar a validação do domínio");
            for (int attempt = 0; attempt < MAX_POLLS; attempt++) {
                Thread.sleep(POLL_INTERVAL_MILLIS);
                HttpResponse polled = signedPost(authorizationUrl, "", accountKey,
                        accountUrl, newNonceUrl);
                requireSuccess(polled, "acompanhar a validação do domínio");
                JSONObject current = polled.json();
                String status = current.optString("status");
                if ("valid".equals(status)) return;
                if ("invalid".equals(status)) {
                    throw new IOException(authorizationProblem(current));
                }
            }
            throw new IOException("Tempo esgotado na validação DNS-01 do domínio");
        } finally {
            if (published) {
                try {
                    duckDns.clearTxt();
                } catch (IOException ignored) {
                    // O TXT expira com o próximo desafio; não oculta o erro principal.
                }
            }
        }
    }

    private void waitForTxt(String hostname, String expected)
            throws IOException, InterruptedException {
        for (int attempt = 0; attempt < 24; attempt++) {
            if (txtResolver.contains(hostname, expected)) return;
            Thread.sleep(5_000L);
        }
        throw new IOException("O TXT do desafio DNS-01 não se propagou em dois minutos");
    }

    private JSONObject pollOrderReady(String orderUrl, KeyPair accountKey,
                                      String accountUrl, String newNonceUrl)
            throws IOException, GeneralSecurityException, JSONException,
            InterruptedException {
        for (int attempt = 0; attempt < MAX_POLLS; attempt++) {
            HttpResponse response = signedPost(orderUrl, "", accountKey, accountUrl,
                    newNonceUrl);
            requireSuccess(response, "acompanhar a autorização do certificado");
            JSONObject order = response.json();
            String status = order.optString("status");
            if ("ready".equals(status) || "valid".equals(status)) return order;
            if ("invalid".equals(status)) {
                throw new IOException(acmeProblem(order, "O pedido ACME foi recusado"));
            }
            Thread.sleep(POLL_INTERVAL_MILLIS);
        }
        throw new IOException("Tempo esgotado aguardando autorização do certificado");
    }

    private JSONObject pollOrderValid(String orderUrl, KeyPair accountKey,
                                      String accountUrl, String newNonceUrl)
            throws IOException, GeneralSecurityException, JSONException,
            InterruptedException {
        for (int attempt = 0; attempt < MAX_POLLS; attempt++) {
            HttpResponse response = signedPost(orderUrl, "", accountKey, accountUrl,
                    newNonceUrl);
            requireSuccess(response, "acompanhar a emissão do certificado");
            JSONObject order = response.json();
            String status = order.optString("status");
            if ("valid".equals(status) && order.has("certificate")) return order;
            if ("invalid".equals(status)) {
                throw new IOException(acmeProblem(order, "A emissão ACME foi recusada"));
            }
            Thread.sleep(POLL_INTERVAL_MILLIS);
        }
        throw new IOException("Tempo esgotado aguardando a emissão do certificado");
    }

    private JSONObject getJson(String url) throws IOException, JSONException {
        HttpsURLConnection connection = open(url);
        connection.setRequestMethod("GET");
        connection.setRequestProperty("Accept", "application/json");
        HttpResponse response = read(connection);
        requireSuccess(response, "consultar o diretório ACME");
        return response.json();
    }

    private HttpResponse signedPost(String url, String payload, KeyPair accountKey,
                                    String accountUrl, String newNonceUrl)
            throws IOException, GeneralSecurityException, JSONException {
        String nonce = newNonce(newNonceUrl);
        JSONObject protectedHeader = new JSONObject();
        protectedHeader.put("alg", "RS256");
        protectedHeader.put("nonce", nonce);
        protectedHeader.put("url", url);
        if (accountUrl == null) {
            protectedHeader.put("jwk", jwk((RSAPublicKey) accountKey.getPublic()));
        } else {
            protectedHeader.put("kid", accountUrl);
        }
        String protectedValue = base64Url(protectedHeader.toString().getBytes(UTF_8));
        String payloadValue = base64Url(payload.getBytes(UTF_8));
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(accountKey.getPrivate());
        signer.update((protectedValue + "." + payloadValue).getBytes(UTF_8));

        JSONObject body = new JSONObject();
        body.put("protected", protectedValue);
        body.put("payload", payloadValue);
        body.put("signature", base64Url(signer.sign()));
        byte[] encoded = body.toString().getBytes(UTF_8);

        HttpsURLConnection connection = open(url);
        connection.setRequestMethod("POST");
        connection.setDoOutput(true);
        connection.setRequestProperty("Content-Type", "application/jose+json");
        connection.setRequestProperty("Accept", "application/json, application/pem-certificate-chain");
        connection.setFixedLengthStreamingMode(encoded.length);
        OutputStream output = connection.getOutputStream();
        try {
            output.write(encoded);
        } finally {
            output.close();
        }
        return read(connection);
    }

    private String newNonce(String url) throws IOException {
        HttpsURLConnection connection = open(url);
        connection.setRequestMethod("HEAD");
        HttpResponse response = read(connection);
        if (response.status < 200 || response.status >= 400 || response.replayNonce == null) {
            throw new IOException("Não foi possível obter um nonce ACME");
        }
        return response.replayNonce;
    }

    private HttpsURLConnection open(String url) throws IOException {
        HttpsURLConnection connection = (HttpsURLConnection) new URL(url).openConnection();
        connection.setSSLSocketFactory(acmeSocketFactory);
        connection.setConnectTimeout(CONNECT_TIMEOUT_MILLIS);
        connection.setReadTimeout(READ_TIMEOUT_MILLIS);
        connection.setInstanceFollowRedirects(false);
        connection.setRequestProperty("User-Agent", "ListaComprasDragonBoard/0.8 ACME");
        connection.setRequestProperty("Accept-Language", "pt-BR");
        return connection;
    }

    private HttpResponse read(HttpURLConnection connection) throws IOException {
        int status = connection.getResponseCode();
        InputStream input = status >= 400 ? connection.getErrorStream() :
                connection.getInputStream();
        byte[] body = input == null ? new byte[0] : readAll(input);
        if (input != null) input.close();
        return new HttpResponse(status, body, connection.getHeaderField("Location"),
                connection.getHeaderField("Replay-Nonce"));
    }

    private byte[] readAll(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int count;
        while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
        return output.toByteArray();
    }

    private JSONObject jwk(RSAPublicKey publicKey) throws JSONException {
        JSONObject jwk = new JSONObject();
        jwk.put("e", base64Url(unsigned(publicKey.getPublicExponent())));
        jwk.put("kty", "RSA");
        jwk.put("n", base64Url(unsigned(publicKey.getModulus())));
        return jwk;
    }

    private String accountThumbprint(KeyPair accountKey)
            throws GeneralSecurityException {
        RSAPublicKey key = (RSAPublicKey) accountKey.getPublic();
        String canonical = "{\"e\":\"" + base64Url(unsigned(key.getPublicExponent())) +
                "\",\"kty\":\"RSA\",\"n\":\"" +
                base64Url(unsigned(key.getModulus())) + "\"}";
        return base64Url(MessageDigest.getInstance("SHA-256")
                .digest(canonical.getBytes(UTF_8)));
    }

    private byte[] unsigned(BigInteger value) {
        byte[] encoded = value.toByteArray();
        if (encoded.length > 1 && encoded[0] == 0) {
            byte[] unsigned = new byte[encoded.length - 1];
            System.arraycopy(encoded, 1, unsigned, 0, unsigned.length);
            return unsigned;
        }
        return encoded;
    }

    private String base64Url(byte[] value) {
        return Base64.encodeToString(value,
                Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
    }

    private void requireSuccess(HttpResponse response, String action) throws IOException {
        if (response.status >= 200 && response.status < 300) return;
        String fallback = "Não foi possível " + action + " (HTTP " + response.status + ")";
        try {
            throw new IOException(acmeProblem(response.json(), fallback));
        } catch (JSONException ignored) {
            throw new IOException(fallback);
        }
    }

    private String acmeProblem(JSONObject object, String fallback) {
        JSONObject error = object.optJSONObject("error");
        String detail = error == null ? object.optString("detail") :
                error.optString("detail");
        return detail == null || detail.length() == 0 ? fallback : detail;
    }

    private String authorizationProblem(JSONObject authorization) {
        JSONArray challenges = authorization.optJSONArray("challenges");
        if (challenges != null) {
            for (int index = 0; index < challenges.length(); index++) {
                JSONObject challenge = challenges.optJSONObject(index);
                if (challenge == null || !"dns-01".equals(challenge.optString("type"))) {
                    continue;
                }
                JSONObject error = challenge.optJSONObject("error");
                if (error != null) {
                    String detail = error.optString("detail");
                    if (detail != null && detail.length() != 0) return detail;
                }
            }
        }
        return acmeProblem(authorization, "A validação DNS-01 do domínio falhou");
    }

    private static final class HttpResponse {
        final int status;
        final byte[] body;
        final String location;
        final String replayNonce;

        HttpResponse(int status, byte[] body, String location, String replayNonce) {
            this.status = status;
            this.body = body;
            this.location = location;
            this.replayNonce = replayNonce;
        }

        JSONObject json() throws JSONException {
            return new JSONObject(new String(body, UTF_8));
        }
    }
}
