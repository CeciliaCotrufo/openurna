package it.poliba.openurna.identity;

import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Development endpoints that show the attributes of the logged-in student and
 * the result of the eligibility check, used to try the login by hand.
 * Not available outside the {@code dev} profile.
 */
@RestController
@Profile("dev")
public class MeController {

    private final IdentityProvider identityProvider;
    private final EligibilityService eligibilityService;

    public MeController(IdentityProvider identityProvider, EligibilityService eligibilityService) {
        this.identityProvider = identityProvider;
        this.eligibilityService = eligibilityService;
    }

    @GetMapping("/me")
    public VoterAttributes me(Authentication session) {
        return identityProvider.getVoterAttributes(session);
    }

    @GetMapping("/me/eligibility")
    public Map<String, Boolean> eligibility(Authentication session) {
        return Map.of("eligible", eligibilityService.isEligible(session));
    }
}