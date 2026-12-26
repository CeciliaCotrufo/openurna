package it.poliba.openurna.commission;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.mapping.GrantedAuthoritiesMapper;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.OidcUserAuthority;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "KEYCLOAK_PANEL_SECRET=test-only")
@AutoConfigureMockMvc
class PanelSecurityTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private GrantedAuthoritiesMapper mapper;

    private List<String> authoritiesFor(String... roles) {
        OidcIdToken token = OidcIdToken.withTokenValue("token").claim("sub", "1").claim("roles", List.of(roles)).build();
        return mapper.mapAuthorities(List.of(new OidcUserAuthority(token))).stream()
                .map(GrantedAuthority::getAuthority).map(String.class::cast).toList();
    }

    @Test
    void anonymousUserIsSentToTheLogin() throws Exception {
        mvc.perform(get("/")).andExpect(status().is3xxRedirection());
    }

    @Test
    void studentCannotEnter() throws Exception {
        mvc.perform(get("/").with(oidcLogin())).andExpect(status().isForbidden());
    }

    @Test
    void healthIsPublic() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    @Test
    void onlyTheCommissionRoleIsRecognised() {
        assertEquals(List.of("ROLE_COMMISSION"), authoritiesFor("commission", "offline_access"));
        assertEquals(List.of(), authoritiesFor("offline_access", "COMMISSION"));
    }

    @Test
    void logoutAlsoClosesTheKeycloakSession() throws Exception {
        mvc.perform(post("/logout").with(oidcLogin()).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location",
                        startsWith("http://localhost:8180/realms/poliba/protocol/openid-connect/logout")));
    }
}
