package it.poliba.openurna.voting;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Pages of the voting app (Controller role of MVC). It has no endpoint that receives
 * data: this server must never see a session, a token or a ballot.
 */
@Controller
public class VotingController {

    private final String identityServer;
    private final String bulletinBoard;

    public VotingController(
            @Value("${openurna.voting.identity-server}") String identityServer,
            @Value("${openurna.voting.bulletin-board}") String bulletinBoard) {
        this.identityServer = identityServer;
        this.bulletinBoard = bulletinBoard;
    }

    @GetMapping("/")
    String vote(Model model) {
        model.addAttribute("identityServer", identityServer);
        model.addAttribute("bulletinBoard", bulletinBoard);
        return "vote";
    }
}
