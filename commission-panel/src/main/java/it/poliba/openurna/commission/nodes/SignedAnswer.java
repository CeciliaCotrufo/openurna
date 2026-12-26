package it.poliba.openurna.commission.nodes;

import it.poliba.openurna.core.bulletin.payload.BulletinJson;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.Signature;
import java.security.SignatureException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;

/**
 * Answer signed by a scrutineer node. This is the only place that knows its format.
 *
 * @param payload     bytes of a JSON, exactly as they were signed (Base64 in the answer)
 * @param signature   ECDSA P-256 on the payload (Base64 in the answer)
 * @param certificate certificate of the signing key, in PEM format
 */
record SignedAnswer(byte[] payload, byte[] signature, String certificate) {

    /**
     * Checks that the certificate belongs to the node and is issued by our authority, then
     * the signature.
     */
    void verify(String nodeName, X509Certificate authority) throws GeneralSecurityException {
        if (payload == null || signature == null || certificate == null) {
            throw new SignatureException("Missing payload, signature or certificate");
        }
        X509Certificate signer = (X509Certificate) CertificateFactory.getInstance("X.509")
                .generateCertificate(new ByteArrayInputStream(certificate.getBytes(StandardCharsets.US_ASCII)));
        signer.verify(authority.getPublicKey());
        signer.checkValidity();
        if (!signer.getSubjectX500Principal().getName().equals("CN=" + nodeName)) {
            throw new SignatureException("The certificate belongs to another component");
        }
        Signature verifier = Signature.getInstance("SHA256withECDSA");
        verifier.initVerify(signer);
        verifier.update(payload);
        if (!verifier.verify(signature)) {
            throw new SignatureException("Wrong signature");
        }
    }

    <T> T read(Class<T> type) {
        return BulletinJson.read(payload, type);
    }
}
