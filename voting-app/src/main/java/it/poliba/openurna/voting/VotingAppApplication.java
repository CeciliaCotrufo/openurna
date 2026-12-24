package it.poliba.openurna.voting;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point of the voting app.
 * <p>
 * It only serves pages and scripts. Tokens and ballots are created in the student's
 * browser, which sends them directly to the other servers (RNF1).
 */
@SpringBootApplication
public class VotingAppApplication {

    static void main(String[] args) {
        SpringApplication.run(VotingAppApplication.class, args);
    }
}
