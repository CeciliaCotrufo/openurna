package it.poliba.openurna.core.bulletin.client;

import org.bouncycastle.asn1.pkcs.PrivateKeyInfo;
import org.bouncycastle.asn1.sec.ECPrivateKey;
import org.bouncycastle.asn1.x509.AlgorithmIdentifier;
import org.bouncycastle.asn1.x9.X9ObjectIdentifiers;
import org.bouncycastle.util.io.pem.PemObject;
import org.bouncycastle.util.io.pem.PemReader;

import javax.net.ssl.KeyManager;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.spec.PKCS8EncodedKeySpec;

/**
 * Files created by {@code generate-certs.sh} for one component: {@code ca.crt},
 * {@code node.crt} and {@code node.key} for TLS, {@code sign.key} and {@code sign.crt} for
 * the signatures.
 */
public final class ComponentCertificates {

    private static final char[] NO_PASSWORD = new char[0];

    private final Path folder;

    public ComponentCertificates(Path folder) {
        this.folder = folder;
    }

    /** Shows the certificate of this component and trusts only the authority of the project (mTLS). */
    public SSLContext sslContext() {
        try {
            KeyStore own = emptyStore();
            own.setKeyEntry("node", privateKey("node.key"), NO_PASSWORD, new Certificate[] {certificate("node.crt")});
            KeyManagerFactory keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            keys.init(own, NO_PASSWORD);

            return trustingOurAuthority(keys.getKeyManagers());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Invalid TLS certificates in " + folder, e);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** For who has no certificate of its own, like the verifier: it only trusts the authority of the project. */
    public SSLContext readerSslContext() {
        try {
            return trustingOurAuthority(null);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Invalid authority certificate in " + folder, e);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private SSLContext trustingOurAuthority(KeyManager[] ownKeys) throws GeneralSecurityException, IOException {
        KeyStore trusted = emptyStore();
        trusted.setCertificateEntry("ca", certificate("ca.crt"));
        TrustManagerFactory trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        trust.init(trusted);

        SSLContext context = SSLContext.getInstance("TLS");
        context.init(ownKeys, trust.getTrustManagers(), null);
        return context;
    }

    /** Key that signs the entries sent to the board, separate from the TLS one. */
    public PrivateKey signingKey() {
        try {
            return privateKey("sign.key");
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Invalid signing key in " + folder, e);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Certificate of the project authority, which signs those of all the components. */
    public X509Certificate authority() {
        try {
            return certificate("ca.crt");
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Invalid authority certificate in " + folder, e);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Name of this component in the certificate of its signing key, for example {@code ballot-box-1}. */
    public String signerName() {
        try {
            return componentName(certificate("sign.crt"));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Invalid signing certificate in " + folder, e);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Name of the component that owns a certificate.
     *
     * @throws GeneralSecurityException if the subject is not only a name, as in our certificates
     */
    public static String componentName(X509Certificate certificate) throws GeneralSecurityException {
        String subject = certificate.getSubjectX500Principal().getName();
        if (!subject.startsWith("CN=") || subject.contains(",")) {
            throw new GeneralSecurityException("Unexpected subject: " + subject);
        }
        return subject.substring("CN=".length());
    }

    /** Signing certificate of another component, copied in this folder as {@code <name>.sign.crt}. */
    public X509Certificate signingCertificate(String component) {
        try {
            X509Certificate certificate = certificate(component + ".sign.crt");
            requireIssuedTo(certificate, component, authority());
            return certificate;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Invalid signing certificate of " + component, e);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** @throws GeneralSecurityException if our authority did not give this certificate to the component */
    public static void requireIssuedTo(X509Certificate certificate, String component, X509Certificate authority)
            throws GeneralSecurityException {
        certificate.verify(authority.getPublicKey());
        certificate.checkValidity();
        if (!certificate.getSubjectX500Principal().getName().equals("CN=" + component)) {
            throw new GeneralSecurityException("The certificate belongs to another component");
        }
    }

    private static KeyStore emptyStore() throws GeneralSecurityException, IOException {
        KeyStore store = KeyStore.getInstance("PKCS12");
        store.load(null, null);
        return store;
    }

    private X509Certificate certificate(String file) throws GeneralSecurityException, IOException {
        try (InputStream in = Files.newInputStream(folder.resolve(file))) {
            return (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(in);
        }
    }

    /** OpenSSL writes the EC keys as "EC PRIVATE KEY", a format that Java cannot read directly. */
    private PrivateKey privateKey(String file) throws GeneralSecurityException, IOException {
        try (PemReader reader = new PemReader(Files.newBufferedReader(folder.resolve(file)))) {
            PemObject pem = reader.readPemObject();
            if (pem == null) {
                throw new GeneralSecurityException("No key in " + file);
            }
            byte[] encoded = pem.getContent();
            if (pem.getType().equals("EC PRIVATE KEY")) {
                ECPrivateKey key = ECPrivateKey.getInstance(encoded);
                encoded = new PrivateKeyInfo(new AlgorithmIdentifier(
                        X9ObjectIdentifiers.id_ecPublicKey, key.getParametersObject()), key).getEncoded();
            }
            return KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(encoded));
        }
    }
}
