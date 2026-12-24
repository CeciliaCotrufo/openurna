package it.poliba.openurna.identity;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

/**
 * Client of the Adapter pattern: checks whether a student has the right to
 * vote (RF4, RNF3).
 * <p>
 * It only knows {@link IdentityProvider}, so the rule is the same for OIDC and
 * SAML logins. It does not check whether the student already received a token:
 * that belongs to the token issuing step.
 */
@Service
@EnableConfigurationProperties(ElectorateCriteria.class)
public class EligibilityService {

    private static final String ACTIVE = "active";

    private final IdentityProvider identityProvider;
    private final ElectorateCriteria criteria;

    public EligibilityService(IdentityProvider identityProvider, ElectorateCriteria criteria) {
        this.identityProvider = identityProvider;
        this.criteria = criteria;
    }

    /**
     * Compares the attributes of the logged-in student with the electorate criteria.
     *
     * @param session the authenticated session created by Spring Security
     * @return {@code true} if the student is enrolled and belongs to an admitted department
     */
    public boolean isEligible(Authentication session) {
        VoterAttributes voter = identityProvider.getVoterAttributes(session);
        return ACTIVE.equals(voter.enrollmentStatus())
                && criteria.departments().contains(voter.department());
    }
}