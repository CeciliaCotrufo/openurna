package it.poliba.openurna.identity;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Entrance for students who come from the voting app: this address requires the login
 * and then goes back to the app. The destination is fixed by the configuration, so
 * nobody can use it to send a student to another site. The home page, where Keycloak
 * returns after the logout, goes to the app without a login.
 */
@Controller
public class VotingAppController {

    private final String votingApp;

    public VotingAppController(@Value("${openurna.voting-app.url}") String votingApp) {
        this.votingApp = votingApp;
    }

    @GetMapping({"/", "/voting-app"})
    String backToTheVotingApp() {
        return "redirect:" + votingApp;
    }
}
