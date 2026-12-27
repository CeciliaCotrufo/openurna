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
    private final String ballotBox;
    private final String bulletinBoard;

    public VotingController(
            @Value("${openurna.voting.identity-server}") String identityServer,
            @Value("${openurna.voting.ballot-box}") String ballotBox,
            @Value("${openurna.voting.bulletin-board}") String bulletinBoard) {
        this.identityServer = identityServer;
        this.ballotBox = ballotBox;
        this.bulletinBoard = bulletinBoard;
    }

    @GetMapping("/")
    String vote(Model model) {
        model.addAttribute("identityServer", identityServer);
        model.addAttribute("ballotBox", ballotBox);
        model.addAttribute("bulletinBoard", bulletinBoard);
        return "vote";
    }

    /** Search of a receipt: it works also without a login and after the vote. */
    @GetMapping("/receipts")
    String receipts(Model model) {
        model.addAttribute("bulletinBoard", bulletinBoard);
        return "receipts";
    }
}
