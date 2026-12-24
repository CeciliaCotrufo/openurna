package it.poliba.openurna.identity;

import org.springframework.security.core.Authentication;

/**
 * Target of the Adapter pattern: the only view of the university identity
 * system known to the rest of the server (RF3, RNF3).
 */
public interface IdentityProvider {

    /**
     * Translates an authenticated login session into the internal format.
     *
     * @param session the authenticated session created by Spring Security
     * @return the attributes of the logged-in student
     * @throws IllegalStateException if the session does not carry them
     */
    VoterAttributes getVoterAttributes(Authentication session);
}