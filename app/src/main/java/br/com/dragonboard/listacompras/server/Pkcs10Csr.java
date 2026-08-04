package br.com.dragonboard.listacompras.server;

import java.nio.charset.Charset;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.Signature;

final class Pkcs10Csr {
    private Pkcs10Csr() {}

    static byte[] create(String hostname, KeyPair keyPair) throws GeneralSecurityException {
        byte[] commonName = DerEncoding.sequence(
                DerEncoding.oid(2, 5, 4, 3),
                DerEncoding.utf8(hostname));
        byte[] subject = DerEncoding.sequence(DerEncoding.set(commonName));

        byte[] generalNames = DerEncoding.sequence(
                DerEncoding.contextPrimitive(2, hostname));
        byte[] subjectAlternativeName = DerEncoding.sequence(
                DerEncoding.oid(2, 5, 29, 17),
                DerEncoding.octetString(generalNames));
        byte[] extensions = DerEncoding.sequence(subjectAlternativeName);
        byte[] extensionRequest = DerEncoding.sequence(
                DerEncoding.oid(1, 2, 840, 113549, 1, 9, 14),
                DerEncoding.set(extensions));
        byte[] attributes = DerEncoding.contextConstructed(0, extensionRequest);

        byte[] requestInfo = DerEncoding.sequence(
                DerEncoding.integerZero(),
                subject,
                keyPair.getPublic().getEncoded(),
                attributes);

        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(keyPair.getPrivate());
        signer.update(requestInfo);
        byte[] signature = signer.sign();

        byte[] algorithm = DerEncoding.sequence(
                DerEncoding.oid(1, 2, 840, 113549, 1, 1, 11),
                DerEncoding.nullValue());
        return DerEncoding.sequence(requestInfo, algorithm,
                DerEncoding.bitString(signature));
    }
}
