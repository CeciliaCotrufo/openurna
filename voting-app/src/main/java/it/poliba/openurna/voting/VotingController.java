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

    private final String electionId;
    private final String identityServer;

    public VotingController(
            @Value("${openurna.election.id}") String electionId,
            @Value("${openurna.voting.identity-server}") String identityServer) {
        this.electionId = electionId;
        this.identityServer = identityServer;
    }

    @GetMapping("/")
    String vote(Model model) {
        model.addAttribute("electionId", electionId);
        model.addAttribute("identityServer", identityServer);
        return "vote";
    }
}
