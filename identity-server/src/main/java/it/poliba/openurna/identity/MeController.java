package it.poliba.openurna.identity;

import org.springframework.context.annotation.Profile;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Development endpoint that shows the attributes of the logged-in student,
 * used to check the login by hand. Not available outside the {@code dev} profile.
 */
@RestController
@Profile("dev")
public class MeController {

    private final IdentityProvider identityProvider;

    public MeController(IdentityProvider identityProvider) {
        this.identityProvider = identityProvider;
    }

    @GetMapping("/me")
    public VoterAttributes me(Authentication session) {
        return identityProvider.getVoterAttributes(session);
    }
}