package it.poliba.openurna.bulletin;

import it.poliba.openurna.core.bulletin.client.ComponentCertificates;
import it.poliba.openurna.core.crypto.EcdsaSigner;
import it.poliba.openurna.core.crypto.Signer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import java.time.Clock;

/** Objects used by the bulletin board, and the origin that can read it from a browser. */
@Configuration
class BoardConfig implements WebMvcConfigurer {

    private static final Logger LOG = LoggerFactory.getLogger(BoardConfig.class);

    private final boolean insecure;
    private final String certificatesFolder;
    private final String votingAppUrl;

    BoardConfig(@Value("${openurna.board.insecure}") boolean insecure,
                @Value("${openurna.board.certificates}") String certificatesFolder,
                @Value("${openurna.voting-app.url}") String votingAppUrl) {
        this.insecure = insecure;
        this.certificatesFolder = certificatesFolder;
        this.votingAppUrl = votingAppUrl;
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    /** In the local tests without certificates the key is new at every start. */
    @Bean
    Signer signer() throws GeneralSecurityException {
        if (hasCertificates()) {
            return new EcdsaSigner(new ComponentCertificates(Path.of(certificatesFolder)).signingKey());
        }
        LOG.warn("LOCAL TESTS ONLY: no TLS, and the senders are not authenticated");
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        return new EcdsaSigner(generator.generateKeyPair().getPrivate());
    }

    @Bean
    SenderAuthenticator senderAuthenticator() {
        if (!hasCertificates()) {
            return new LocalSenderAuthenticator();
        }
        ComponentCertificates signers = new ComponentCertificates(Path.of(certificatesFolder, "public"));
        return new CertificateSenderAuthenticator(name -> signers.signingCertificate(name).getPublicKey());
    }

    /** From the browser the board can only be read, and only by the voting app. */
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**").allowedOrigins(votingAppUrl).allowedMethods("GET");
    }

    /** Without certificates the board starts only if somebody asks for it explicitly. */
    private boolean hasCertificates() {
        if (certificatesFolder.isBlank() && !insecure) {
            throw new IllegalStateException("No certificates: set BOARD_CERTIFICATES, "
                    + "or BOARD_INSECURE=true only for the local tests");
        }
        return !certificatesFolder.isBlank();
    }
}
