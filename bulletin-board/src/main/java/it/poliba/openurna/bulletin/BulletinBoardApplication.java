package it.poliba.openurna.bulletin;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point of the bulletin board service.
 * <p>
 * The bulletin board is the append-only shared repository of the election:
 * the ballot box writes encrypted ballots to it, while voters, scrutineer
 * nodes and observers read it to verify the election (RNF2, RNF4).
 */

@SpringBootApplication
public class BulletinBoardApplication {
    public static void main(String[] args){
        SpringApplication.run(BulletinBoardApplication.class, args);
    }
}