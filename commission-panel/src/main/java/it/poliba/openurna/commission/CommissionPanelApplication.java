package it.poliba.openurna.commission;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point of the commission panel.
 * <p>
 * The electoral commission uses it to configure the election and to change its
 * phases (RF1, RF10, RF11). It never sees who votes and cannot decrypt the ballots.
 */
@SpringBootApplication
public class CommissionPanelApplication {

    static void main(String[] args) {
        SpringApplication.run(CommissionPanelApplication.class, args);
    }
}
