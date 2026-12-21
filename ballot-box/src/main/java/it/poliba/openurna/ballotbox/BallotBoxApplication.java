package it.poliba.openurna.ballotbox;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;


/**
 * Entry point of the ballot box service.
 * <p>
 * Receives encrypted ballots together with a blind-signed voting token,
 * validates them, stores them permanently and returns a signed receipt to
 * the voter (RF5). Ballots are then published to the bulletin board in
 * shuffled batches with a random delay, so that their timing cannot be
 * linked to the voter's login (RNF1). It never learns the voter's identity.
 */

@SpringBootApplication
public class BallotBoxApplication {
    static void main(String[] args){
        SpringApplication.run(BallotBoxApplication.class, args);
    }
}

