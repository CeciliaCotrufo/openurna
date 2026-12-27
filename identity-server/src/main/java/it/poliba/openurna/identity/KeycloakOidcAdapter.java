package it.poliba.openurna.identity;

import org.springframework.context.annotation.Profile;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Component;

/**
 * Adapter of the Adapter pattern for OpenID Connect logins (RF3).
 * <p>
 * Translates the claims of the {@link OidcUser} (the adaptee) into
 * {@link VoterAttributes} and discards everything else. Active in the
 * {@code dev} profile, where Keycloak simulates the university login.
 */
@Component
@Profile("dev")
public class KeycloakOidcAdapter implements IdentityProvider {

    private static final String STUDENT_ID = "student_id";
    private static final String ENROLLMENT_STATUS = "enrollment_status";
    private static final String DEPARTMENT = "department";

    @Override
    public VoterAttributes getVoterAttributes(Authentication session) {
        if (session == null || !(session.getPrincipal() instanceof OidcUser user)) {
            throw new IllegalStateException("The session does not come from an OIDC login");
        }
        if (isMissing(user.getClaimAsString(STUDENT_ID))) {
            throw new NotAStudentException();
        }
        return new VoterAttributes(
                requiredClaim(user, STUDENT_ID),
                requiredClaim(user, ENROLLMENT_STATUS),
                requiredClaim(user, DEPARTMENT));
    }

    private static String requiredClaim(OidcUser user, String name) {
        String value = user.getClaimAsString(name);
        if (isMissing(value)) {
            throw new IllegalStateException("Missing claim in the ID token: " + name);
        }
        return value;
    }

    private static boolean isMissing(String value) {
        return value == null || value.isBlank();
    }
}