package it.poliba.openurna.bulletin;

import it.poliba.openurna.core.crypto.EcdsaSigner;
import it.poliba.openurna.core.crypto.Signer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.security.GeneralSecurityException;
import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import java.time.Clock;

/** Objects used by the bulletin board, and the origin that can read it from a browser. */
@Configuration
class BoardConfig implements WebMvcConfigurer {

    private static final Logger LOG = LoggerFactory.getLogger(BoardConfig.class);

    private final boolean insecure;
    private final String votingAppUrl;

    BoardConfig(@Value("${openurna.board.insecure}") boolean insecure,
                @Value("${openurna.voting-app.url}") String votingAppUrl) {
        this.insecure = insecure;
        this.votingAppUrl = votingAppUrl;
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    /** In the local tests the key is new at every start. */
    @Bean
    Signer signer() throws GeneralSecurityException {
        requireInsecure();
        LOG.warn("LOCAL TESTS ONLY: no TLS, and the senders are not authenticated");
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        return new EcdsaSigner(generator.generateKeyPair().getPrivate());
    }

    @Bean
    SenderAuthenticator senderAuthenticator() {
        requireInsecure();
        return new LocalSenderAuthenticator();
    }

    /** From the browser the board can only be read, and only by the voting app. */
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**").allowedOrigins(votingAppUrl).allowedMethods("GET");
    }

    /** Without certificates the board starts only if somebody asks for it explicitly. */
    private void requireInsecure() {
        if (!insecure) {
            throw new IllegalStateException("Certificates are not supported yet: "
                    + "set BOARD_INSECURE=true to start the board for local tests");
        }
    }
}