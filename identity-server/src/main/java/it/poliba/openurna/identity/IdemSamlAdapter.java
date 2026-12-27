package it.poliba.openurna.identity;

import org.springframework.context.annotation.Profile;
import org.springframework.security.core.Authentication;
import org.springframework.security.saml2.provider.service.authentication.Saml2AuthenticatedPrincipal;
import org.springframework.stereotype.Component;

/**
 * Adapter of the Adapter pattern for SAML logins (RF3).
 * <p>
 * Translates the attributes of the {@link Saml2AuthenticatedPrincipal} (the
 * adaptee) into {@link VoterAttributes} and discards everything else. Active in
 * the {@code idem} profile, for the university login of the IDEM federation.
 */
@Component
@Profile("idem")
@SuppressWarnings("deprecation") // adaptee named in the delivered design; Spring Security 7 deprecates it
public class IdemSamlAdapter implements IdentityProvider {

    private static final String STUDENT_ID = "student_id";
    private static final String ENROLLMENT_STATUS = "enrollment_status";
    private static final String DEPARTMENT = "department";

    @Override
    public VoterAttributes getVoterAttributes(Authentication session) {
        if (session == null || !(session.getPrincipal() instanceof Saml2AuthenticatedPrincipal user)) {
            throw new IllegalStateException("The session does not come from a SAML login");
        }
        if (isMissing(user.getFirstAttribute(STUDENT_ID))) {
            throw new NotAStudentException();
        }
        return new VoterAttributes(
                requiredAttribute(user, STUDENT_ID),
                requiredAttribute(user, ENROLLMENT_STATUS),
                requiredAttribute(user, DEPARTMENT));
    }

    private static String requiredAttribute(Saml2AuthenticatedPrincipal user, String name) {
        Object value = user.getFirstAttribute(name);
        if (isMissing(value)) {
            throw new IllegalStateException("Missing attribute in the SAML assertion: " + name);
        }
        return value.toString();
    }

    private static boolean isMissing(Object value) {
        return value == null || value.toString().isBlank();
    }
}