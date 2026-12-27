package it.poliba.openurna.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.saml2.provider.service.authentication.DefaultSaml2AuthenticatedPrincipal;

@SuppressWarnings("deprecation")
class IdemSamlAdapterTest {

    private final IdentityProvider adapter = new IdemSamlAdapter();

    private static Authentication login(Map<String, List<Object>> attributes) {
        return new TestingAuthenticationToken(
                new DefaultSaml2AuthenticatedPrincipal("student", attributes), null);
    }

    @Test
    void translatesAttributesOfActiveStudent() {
        Authentication session = login(Map.of(
                "student_id", List.of("100001"),
                "enrollment_status", List.of("active"),
                "department", List.of("DEI")));
        assertEquals(new VoterAttributes("100001", "active", "DEI"), adapter.getVoterAttributes(session));
    }

    @Test
    void missingAttributeIsRejected() {
        Authentication session = login(Map.of(
                "student_id", List.of("100001"),
                "department", List.of("DEI")));
        assertThrows(IllegalStateException.class, () -> adapter.getVoterAttributes(session));
    }

    @Test
    void accountWithoutStudentNumberIsNotAStudent() {
        assertThrows(NotAStudentException.class, () -> adapter.getVoterAttributes(login(Map.of())));
    }

    @Test
    void nonSamlSessionIsRejected() {
        Authentication session = new TestingAuthenticationToken("m.rossi", null);
        assertThrows(IllegalStateException.class, () -> adapter.getVoterAttributes(session));
    }
}
