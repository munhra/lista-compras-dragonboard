package br.com.dragonboard.listacompras.server;

import android.content.Context;

import br.com.dragonboard.listacompras.R;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Principal;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Collection;
import java.util.Date;
import java.util.ArrayList;
import java.util.List;

import javax.net.ssl.KeyManager;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLServerSocketFactory;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import javax.net.ssl.X509KeyManager;
import java.net.Socket;

public final class HttpsCertificateStore {
    private static final long RENEW_BEFORE_MILLIS = 15L * 24L * 60L * 60L * 1000L;
    private final Context appContext;
    private final File directory;

    public HttpsCertificateStore(Context context) {
        appContext = context.getApplicationContext();
        directory = new File(appContext.getNoBackupFilesDir(), "https");
        if (!directory.exists() && !directory.mkdirs()) {
            throw new IllegalStateException("Não foi possível criar o armazenamento HTTPS");
        }
    }

    public synchronized KeyPair accountKeyPair()
            throws IOException, GeneralSecurityException {
        return loadOrCreateKeyPair("account");
    }

    public synchronized KeyPair domainKeyPair()
            throws IOException, GeneralSecurityException {
        return loadOrCreateKeyPair("domain");
    }

    public synchronized boolean hasUsableCertificate(long now, String hostname) {
        try {
            X509Certificate leaf = certificateChain()[0];
            leaf.checkValidity(new Date(now));
            return leaf.getPublicKey().equals(domainKeyPair().getPublic()) &&
                    coversHostname(leaf, hostname);
        } catch (Exception ignored) {
            return false;
        }
    }

    public synchronized boolean needsRenewal(long now, String hostname) {
        try {
            X509Certificate leaf = certificateChain()[0];
            leaf.checkValidity(new Date(now));
            return !coversHostname(leaf, hostname) ||
                    leaf.getNotAfter().getTime() - now <= RENEW_BEFORE_MILLIS;
        } catch (Exception ignored) {
            return true;
        }
    }

    public synchronized Date expiresAt() {
        try {
            return certificateChain()[0].getNotAfter();
        } catch (Exception ignored) {
            return null;
        }
    }

    public synchronized void saveCertificateChain(byte[] pemChain, String hostname)
            throws IOException, GeneralSecurityException {
        X509Certificate[] parsed = parseCertificateChain(pemChain);
        if (parsed.length == 0) throw new GeneralSecurityException("Cadeia TLS vazia");
        if (!parsed[0].getPublicKey().equals(domainKeyPair().getPublic())) {
            throw new GeneralSecurityException("Certificado não corresponde à chave do domínio");
        }
        if (!coversHostname(parsed[0], hostname)) {
            throw new GeneralSecurityException("Certificado emitido para outro hostname");
        }
        parsed[0].checkValidity();
        writeAtomically(new File(directory, "certificate-chain.pem"), pemChain);
    }

    public synchronized SSLServerSocketFactory serverSocketFactory()
            throws IOException, GeneralSecurityException {
        X509Certificate[] issuedChain = certificateChain();
        final X509Certificate[] chain = new X509Certificate[issuedChain.length + 1];
        System.arraycopy(issuedChain, 0, chain, 0, issuedChain.length);
        chain[issuedChain.length] = isrgRootCertificate();
        final PrivateKey privateKey = domainKeyPair().getPrivate();
        X509KeyManager keyManager = new X509KeyManager() {
            @Override public String[] getClientAliases(String keyType, Principal[] issuers) {
                return null;
            }

            @Override public String chooseClientAlias(String[] keyTypes, Principal[] issuers,
                                                      Socket socket) {
                return null;
            }

            @Override public String[] getServerAliases(String keyType, Principal[] issuers) {
                return "RSA".equalsIgnoreCase(keyType) ? new String[] {"dragonboard"} : null;
            }

            @Override public String chooseServerAlias(String keyType, Principal[] issuers,
                                                      Socket socket) {
                return "RSA".equalsIgnoreCase(keyType) ? "dragonboard" : null;
            }

            @Override public X509Certificate[] getCertificateChain(String alias) {
                return "dragonboard".equals(alias) ? chain.clone() : null;
            }

            @Override public PrivateKey getPrivateKey(String alias) {
                return "dragonboard".equals(alias) ? privateKey : null;
            }
        };
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(new KeyManager[] {keyManager}, null, null);
        return context.getServerSocketFactory();
    }

    public SSLSocketFactory acmeSocketFactory() throws GeneralSecurityException, IOException {
        Certificate root = isrgRootCertificate();
        KeyStore trustStore = KeyStore.getInstance(KeyStore.getDefaultType());
        trustStore.load(null, null);
        trustStore.setCertificateEntry("isrg-root-x1", root);
        TrustManagerFactory trustManagers = TrustManagerFactory.getInstance(
                TrustManagerFactory.getDefaultAlgorithm());
        trustManagers.init(trustStore);
        final X509TrustManager isrgTrust = x509TrustManager(trustManagers.getTrustManagers());
        TrustManagerFactory systemManagers = TrustManagerFactory.getInstance(
                TrustManagerFactory.getDefaultAlgorithm());
        systemManagers.init((KeyStore) null);
        final X509TrustManager systemTrust = x509TrustManager(
                systemManagers.getTrustManagers());
        X509TrustManager combinedTrust = new X509TrustManager() {
            @Override public void checkClientTrusted(X509Certificate[] chain, String authType)
                    throws CertificateException {
                systemTrust.checkClientTrusted(chain, authType);
            }

            @Override public void checkServerTrusted(X509Certificate[] chain, String authType)
                    throws CertificateException {
                try {
                    systemTrust.checkServerTrusted(chain, authType);
                } catch (CertificateException systemError) {
                    isrgTrust.checkServerTrusted(chain, authType);
                }
            }

            @Override public X509Certificate[] getAcceptedIssuers() {
                X509Certificate[] system = systemTrust.getAcceptedIssuers();
                X509Certificate[] isrg = isrgTrust.getAcceptedIssuers();
                X509Certificate[] combined = new X509Certificate[system.length + isrg.length];
                System.arraycopy(system, 0, combined, 0, system.length);
                System.arraycopy(isrg, 0, combined, system.length, isrg.length);
                return combined;
            }
        };
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(null, new TrustManager[] {combinedTrust}, null);
        return context.getSocketFactory();
    }

    private X509Certificate isrgRootCertificate()
            throws GeneralSecurityException, IOException {
        CertificateFactory certificates = CertificateFactory.getInstance("X.509");
        InputStream input = appContext.getResources().openRawResource(R.raw.isrg_root_x1);
        try {
            return (X509Certificate) certificates.generateCertificate(input);
        } finally {
            input.close();
        }
    }

    private X509TrustManager x509TrustManager(TrustManager[] managers)
            throws GeneralSecurityException {
        for (TrustManager manager : managers) {
            if (manager instanceof X509TrustManager) return (X509TrustManager) manager;
        }
        throw new GeneralSecurityException("Gerenciador de confiança X.509 indisponível");
    }

    private KeyPair loadOrCreateKeyPair(String name)
            throws IOException, GeneralSecurityException {
        File privateFile = new File(directory, name + "-private.der");
        File publicFile = new File(directory, name + "-public.der");
        if (privateFile.isFile() && publicFile.isFile()) {
            try {
                KeyFactory factory = KeyFactory.getInstance("RSA");
                PrivateKey privateKey = factory.generatePrivate(
                        new PKCS8EncodedKeySpec(readFile(privateFile)));
                PublicKey publicKey = factory.generatePublic(
                        new X509EncodedKeySpec(readFile(publicFile)));
                return new KeyPair(publicKey, privateKey);
            } catch (GeneralSecurityException error) {
                // Substitui o par corrompido por um novo par consistente.
            }
        }
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair generated = generator.generateKeyPair();
        writeAtomically(privateFile, generated.getPrivate().getEncoded());
        writeAtomically(publicFile, generated.getPublic().getEncoded());
        return generated;
    }

    private X509Certificate[] certificateChain()
            throws IOException, GeneralSecurityException {
        File file = new File(directory, "certificate-chain.pem");
        if (!file.isFile()) throw new IOException("Certificado HTTPS ainda não emitido");
        return parseCertificateChain(readFile(file));
    }

    private X509Certificate[] parseCertificateChain(byte[] encoded)
            throws GeneralSecurityException {
        CertificateFactory factory = CertificateFactory.getInstance("X.509");
        String pem;
        try {
            pem = new String(encoded, "US-ASCII");
        } catch (java.io.UnsupportedEncodingException impossible) {
            throw new GeneralSecurityException(impossible);
        }
        final String begin = "-----BEGIN CERTIFICATE-----";
        final String end = "-----END CERTIFICATE-----";
        List<X509Certificate> pemCertificates = new ArrayList<X509Certificate>();
        int searchFrom = 0;
        while (true) {
            int blockStart = pem.indexOf(begin, searchFrom);
            if (blockStart < 0) break;
            int blockEnd = pem.indexOf(end, blockStart + begin.length());
            if (blockEnd < 0) {
                throw new GeneralSecurityException("Bloco PEM de certificado incompleto");
            }
            blockEnd += end.length();
            byte[] block;
            try {
                block = pem.substring(blockStart, blockEnd).getBytes("US-ASCII");
            } catch (java.io.UnsupportedEncodingException impossible) {
                throw new GeneralSecurityException(impossible);
            }
            pemCertificates.add((X509Certificate) factory.generateCertificate(
                    new ByteArrayInputStream(block)));
            searchFrom = blockEnd;
        }
        if (!pemCertificates.isEmpty()) {
            return pemCertificates.toArray(
                    new X509Certificate[pemCertificates.size()]);
        }
        Collection<? extends Certificate> parsed = factory.generateCertificates(
                new ByteArrayInputStream(encoded));
        X509Certificate[] result = new X509Certificate[parsed.size()];
        int index = 0;
        for (Certificate certificate : parsed) {
            result[index++] = (X509Certificate) certificate;
        }
        return result;
    }

    private boolean coversHostname(X509Certificate certificate, String hostname)
            throws GeneralSecurityException {
        if (hostname == null) return false;
        Collection<List<?>> names = certificate.getSubjectAlternativeNames();
        if (names == null) return false;
        for (List<?> name : names) {
            if (name.size() >= 2 && Integer.valueOf(2).equals(name.get(0)) &&
                    hostname.equalsIgnoreCase(String.valueOf(name.get(1)))) {
                return true;
            }
        }
        return false;
    }

    private byte[] readFile(File file) throws IOException {
        FileInputStream input = new FileInputStream(file);
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            return output.toByteArray();
        } finally {
            input.close();
        }
    }

    private void writeAtomically(File target, byte[] content) throws IOException {
        File temporary = new File(directory, target.getName() + ".new");
        FileOutputStream output = new FileOutputStream(temporary);
        try {
            output.write(content);
            output.getFD().sync();
        } finally {
            output.close();
        }
        if (target.exists() && !target.delete()) {
            throw new IOException("Não foi possível substituir " + target.getName());
        }
        if (!temporary.renameTo(target)) {
            throw new IOException("Não foi possível ativar " + target.getName());
        }
    }
}
