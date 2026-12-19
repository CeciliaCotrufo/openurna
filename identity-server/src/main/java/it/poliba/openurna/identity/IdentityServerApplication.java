package it.poliba.openurna.identity;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point of the identity server.
 * <p>
 * Authenticates students through the university identity provider,
 * checks voting eligibility and issues blind-signed voting tokens
 * (RF3, RF4). It never sees the ballots.
 */

@SpringBootApplication
public class IdentityServerApplication {
    static void main(String[] args){
        SpringApplication.run(IdentityServerApplication.class, args);
    }
}
