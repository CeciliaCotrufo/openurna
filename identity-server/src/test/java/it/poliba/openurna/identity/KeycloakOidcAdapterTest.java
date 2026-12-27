package it.poliba.openurna.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;

class KeycloakOidcAdapterTest {

    private final IdentityProvider adapter = new KeycloakOidcAdapter();

    private static Authentication login(Map<String, Object> studentClaims) {
        Map<String, Object> claims = new HashMap<>(studentClaims);
        claims.put("sub", "test-subject");
        OidcIdToken token = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(60), claims);
        return new TestingAuthenticationToken(new DefaultOidcUser(List.of(), token), null);
    }

    @Test
    void translatesClaimsOfActiveStudent() {
        Authentication session = login(Map.of(
                "student_id", "100001", "enrollment_status", "active", "department", "DEI"));
        assertEquals(new VoterAttributes("100001", "active", "DEI"), adapter.getVoterAttributes(session));
    }

    @Test
    void keepsInactiveStatusForEligibilityCheck() {
        Authentication session = login(Map.of(
                "student_id", "100003", "enrollment_status", "inactive", "department", "DEI"));
        assertEquals("inactive", adapter.getVoterAttributes(session).enrollmentStatus());
    }

    @Test
    void missingClaimIsRejected() {
        Authentication session = login(Map.of("student_id", "100001", "department", "DEI"));
        assertThrows(IllegalStateException.class, () -> adapter.getVoterAttributes(session));
    }

    @Test
    void accountWithoutStudentNumberIsNotAStudent() {
        assertThrows(NotAStudentException.class, () -> adapter.getVoterAttributes(login(Map.of())));
    }

    @Test
    void nonOidcSessionIsRejected() {
        Authentication session = new TestingAuthenticationToken("m.rossi", null);
        assertThrows(IllegalStateException.class, () -> adapter.getVoterAttributes(session));
    }
}