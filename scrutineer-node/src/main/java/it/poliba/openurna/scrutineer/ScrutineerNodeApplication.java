package it.poliba.openurna.scrutineer;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point of a scrutineer node.
 * <p>
 * Each candidate list runs its own node. A node keeps a local replica of
 * the bulletin board, periodically compares it with the other nodes to
 * detect tampering (RF6, RF8, RNF2), and holds one share of the election
 * private key, which it uses during the threshold decryption of the tally
 * (RF11).
 */

@SpringBootApplication
public class ScrutineerNodeApplication {
    static void main(String[] args){
        SpringApplication.run(ScrutineerNodeApplication.class, args);
    }
}
