package it.poliba.openurna.identity;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.saml2.provider.service.authentication.DefaultSaml2AuthenticatedPrincipal;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.context.annotation.Import;

@SpringBootTest(properties = "spring.security.saml2.relyingparty.registration.idem.assertingparty.metadata-uri="
        + "classpath:idp-metadata.xml")
@AutoConfigureMockMvc
@Import(TestDatabase.class)
@ActiveProfiles("idem")
@SuppressWarnings("deprecation")
class SamlLoginSecurityTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void healthIsPublic() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    @Test
    void meRequiresSamlLogin() throws Exception {
        mvc.perform(get("/me"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", containsString("/saml2/authenticate")));
    }

    @Test
    void loginSendsSamlRequestToTheIdentityProvider() throws Exception {
        mvc.perform(get("/saml2/authenticate").param("registrationId", "idem"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString("http://localhost:8180/realms/poliba/protocol/saml"),
                        containsString("SAMLRequest"))));
    }

    @Test
    void meShowsOnlyVoterAttributes() throws Exception {
        TestingAuthenticationToken session = new TestingAuthenticationToken(
                new DefaultSaml2AuthenticatedPrincipal("student", Map.of(
                        "student_id", List.of("100001"),
                        "enrollment_status", List.of("active"),
                        "department", List.of("DEI"))),
                null, "ROLE_USER");
        mvc.perform(get("/me").with(authentication(session)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$.studentId").value("100001"))
                .andExpect(jsonPath("$.enrollmentStatus").value("active"))
                .andExpect(jsonPath("$.department").value("DEI"));
    }
}
