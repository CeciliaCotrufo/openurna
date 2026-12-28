package it.poliba.openurna.ballotbox;

import it.poliba.openurna.core.CryptoContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Gives the only instance of the cryptographic context to the validators (Singleton pattern). */
@Configuration
class CryptoConfig {

    @Bean
    CryptoContext cryptoContext() {
        return CryptoContext.getInstance();
    }
}
