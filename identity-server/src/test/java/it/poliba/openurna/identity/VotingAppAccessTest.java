package it.poliba.openurna.identity;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest(properties = "KEYCLOAK_OIDC_SECRET=test-only")
@AutoConfigureMockMvc
@Import(TestDatabase.class)
@ActiveProfiles("dev")
class VotingAppAccessTest {

    private static final String VOTING_APP = "http://localhost:8087";

    @Autowired
    private MockMvc mvc;

    /** The question that the browser asks before sending the real request. */
    private ResultActions askPermission(String origin) throws Exception {
        return mvc.perform(options("/elections/demo-2026/blind-signatures")
                .header(HttpHeaders.ORIGIN, origin)
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "content-type,x-xsrf-token"));
    }

    @Test
    void votingAppCanCallTheServerWithTheSession() throws Exception {
        askPermission(VOTING_APP)
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, VOTING_APP))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));
    }

    @Test
    void otherOriginsAreRefused() throws Exception {
        askPermission("http://localhost:8088").andExpect(status().isForbidden());
        askPermission("https://example.org").andExpect(status().isForbidden());
    }

    @Test
    void entranceRequiresTheLoginAndGoesBackToTheApp() throws Exception {
        mvc.perform(get("/voting-app")).andExpect(redirectedUrl("/oauth2/authorization/keycloak"));
        mvc.perform(get("/voting-app").with(oidcLogin())).andExpect(redirectedUrl(VOTING_APP));
    }
}
