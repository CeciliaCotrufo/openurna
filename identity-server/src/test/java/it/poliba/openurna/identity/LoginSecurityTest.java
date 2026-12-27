package it.poliba.openurna.identity;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.context.annotation.Import;

@SpringBootTest(properties = "KEYCLOAK_OIDC_SECRET=test-only")
@AutoConfigureMockMvc
@Import(TestDatabase.class)
@ActiveProfiles("dev")
class LoginSecurityTest {

    private static final String ISSUER = "http://localhost:8180/realms/poliba";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ClientRegistrationRepository registrations;

    @MockitoBean
    private ElectorateCriteria electorate;

    @Test
    void healthIsPublic() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    @Test
    void loginGoesToKeycloakWithPkce() throws Exception {
        mvc.perform(get("/oauth2/authorization/keycloak"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", allOf(
                        startsWith(ISSUER + "/protocol/openid-connect/auth?"),
                        containsString("code_challenge_method=S256"))));
    }

    @Test
    void meRequiresLogin() throws Exception {
        mvc.perform(get("/me")).andExpect(status().is3xxRedirection());
    }

    @Test
    void meShowsOnlyVoterAttributes() throws Exception {
        mvc.perform(get("/me").with(oidcLogin().idToken(token -> token
                        .claim("student_id", "100001")
                        .claim("enrollment_status", "active")
                        .claim("department", "DEI"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$.studentId").value("100001"))
                .andExpect(jsonPath("$.enrollmentStatus").value("active"))
                .andExpect(jsonPath("$.department").value("DEI"));
    }

    private ResultActions askEligibility() throws Exception {
        return mvc.perform(get("/me/eligibility").with(oidcLogin().idToken(token -> token
                .claim("student_id", "100001")
                .claim("enrollment_status", "active")
                .claim("department", "DEI"))));
    }

    @Test
    void eligibilityUsesTheDepartmentsOfTheElection() throws Exception {
        when(electorate.departments()).thenReturn(Set.of("DEI"), Set.of("DMMM"));

        askEligibility().andExpect(status().isOk()).andExpect(jsonPath("$.eligible").value(true));
        askEligibility().andExpect(status().isOk()).andExpect(jsonPath("$.eligible").value(false));
    }

    /** A student must not read "you cannot vote" only because the board was not read yet. */
    @Test
    void eligibilityIsUnknownWithoutAPublishedElection() throws Exception {
        when(electorate.departments()).thenThrow(new ElectionNotPublishedException("demo-2026"));

        askEligibility().andExpect(status().isServiceUnavailable());
    }

    @Test
    void idTokenFromAnotherIssuerIsRejected() {
        assertFalse(isRejected(ISSUER));
        assertTrue(isRejected("http://keycloak:8080/realms/poliba"));
    }

    private boolean isRejected(String issuer) {
        Jwt token = Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .issuer(issuer)
                .subject("test-subject")
                .audience(List.of("openurna-identity-server"))
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60))
                .build();
        return SecurityConfig.idTokenValidator(registrations.findByRegistrationId("keycloak"), ISSUER)
                .validate(token)
                .hasErrors();
    }
}