package it.poliba.openurna.commission;

import it.poliba.openurna.commission.nodes.FakeNodes;
import it.poliba.openurna.core.election.BallotOption;
import it.poliba.openurna.core.election.ElectionConfig;
import it.poliba.openurna.core.election.ElectionPhase;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.OidcLoginRequestPostProcessor;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.io.IOException;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "KEYCLOAK_PANEL_SECRET=test-only")
@AutoConfigureMockMvc
@Import(InMemoryElectionBoard.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class PanelControllerTest {

    private static FakeNodes nodes;

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ElectionPanelService service;

    @BeforeAll
    static void startNodes() throws IOException {
        nodes = new FakeNodes();
    }

    @AfterAll
    static void stopNodes() {
        nodes.close();
    }

    @DynamicPropertySource
    static void nodeAddresses(DynamicPropertyRegistry registry) {
        registry.add("openurna.scrutineers", () -> String.join(",", nodes.addresses()));
    }

    @BeforeEach
    void keysAreReady() {
        nodes.allCompleted();
    }

    private static OidcLoginRequestPostProcessor commission() {
        return oidcLogin().authorities(() -> "ROLE_COMMISSION");
    }

    private static MockHttpServletRequestBuilder send(String path) {
        return post(path).with(commission()).with(csrf());
    }

    private static MockHttpServletRequestBuilder form(String countingRule, String closesAt) {
        return send("/configuration")
                .param("electionId", "demo-2026")
                .param("title", "Consiglio DEI")
                .param("departments", "DEI, DMMM")
                .param("seats", "3")
                .param("opensAt", "2027-03-01T09:00")
                .param("closesAt", closesAt)
                .param("countingRule", countingRule)
                .param("lists[0].name", "Lista A")
                .param("lists[0].candidates", "Mario Rossi\r\n\r\nPaolo Verdi")
                .param("lists[1].name", " ")
                .param("lists[2].name", "<b>Lista B</b>");
    }

    private void assertProblem(MockHttpServletRequestBuilder request, String message) throws Exception {
        mvc.perform(request).andExpect(status().isOk()).andExpect(content().string(containsString(message)));
        assertNull(service.current().config());
    }

    @Test
    void configurationIsSaved() throws Exception {
        mvc.perform(form("LIST_WITH_PREFERENCE", "2027-03-02T19:00")).andExpect(redirectedUrl("/"));

        ElectionConfig config = service.current().config();
        assertEquals(List.of("DEI", "DMMM"), config.departments());
        assertEquals(Instant.parse("2027-03-01T08:00:00Z"), config.opensAt());
        assertEquals(List.of("lista-1", "lista-1:candidato-1", "lista-1:candidato-2", "lista-2", "BLANK"),
                config.options().stream().map(BallotOption::id).toList());

        mvc.perform(get("/").with(commission()))
                .andExpect(content().string(containsString("Paolo Verdi")))
                .andExpect(content().string(not(containsString("<b>Lista B</b>"))));
        mvc.perform(get("/configuration").with(commission()))
                .andExpect(content().string(containsString("value=\"2027-03-01T09:00\"")));
    }

    @Test
    void wrongValuesAreExplained() throws Exception {
        assertProblem(form("LIST_WITH_PREFERENCE", "2027-03-01T08:00"), "La chiusura deve essere dopo");
        assertProblem(form("LIST_WITH_PREFERENCE", ""), "Compila tutti i campi");
        assertProblem(form("LIST_WITH_PREFERENCE", "domani"), "Un numero o una data non è valido");
        assertProblem(form("LIST_WITH_PREFERENCE", "domani").param("addList", ""), "Un numero o una data");
        assertProblem(form("LIST_PLURALITY", "2027-03-02T19:00"), "assegna un solo seggio");
        assertProblem(form("OTHER", "2027-03-02T19:00"), "Configurazione non valida");
    }

    @Test
    void addingAListKeepsTheFields() throws Exception {
        assertProblem(form("LIST_WITH_PREFERENCE", "2027-03-02T19:00").param("addList", ""), "lists[3].name");
        assertProblem(form("LIST_WITH_PREFERENCE", "2027-03-02T19:00").param("addList", ""), "Paolo Verdi");
    }

    @Test
    void electionIsPublishedOpenedAndClosed() throws Exception {
        mvc.perform(form("LIST_WITH_PREFERENCE", "2027-03-02T19:00"));
        mvc.perform(send("/configuration/publish")).andExpect(redirectedUrl("/"));
        mvc.perform(get("/configuration").with(commission())).andExpect(redirectedUrl("/"));

        mvc.perform(send("/open")).andExpect(redirectedUrl("/"));
        mvc.perform(get("/").with(commission())).andExpect(content().string(containsString("Voto aperto")));
        mvc.perform(send("/close")).andExpect(redirectedUrl("/"));
        assertEquals(ElectionPhase.CLOSED, service.current().phase());
    }

    @Test
    void keyIsCreatedBeforeThePublication() throws Exception {
        Arrays.fill(nodes.status, "NOT_STARTED");
        nodes.started.clear();
        mvc.perform(form("LIST_WITH_PREFERENCE", "2027-03-02T19:00"));
        mvc.perform(get("/").with(commission()))
                .andExpect(content().string(containsString("Crea la chiave")))
                .andExpect(content().string(not(containsString("Pubblica la configurazione"))));

        mvc.perform(send("/key")).andExpect(redirectedUrl("/")).andExpect(flash().attributeCount(0));
        assertEquals(3, nodes.started.size());

        Arrays.fill(nodes.status, "RUNNING");
        mvc.perform(get("/").with(commission()))
                .andExpect(header().string("Refresh", "3"))
                .andExpect(content().string(containsString("Creazione in corso")))
                .andExpect(content().string(not(containsString("Crea la chiave"))));
        mvc.perform(send("/configuration/publish")).andExpect(
                flash().attribute("problem", "Lo scrutatore 1 non ha ancora la chiave di questa elezione."));

        nodes.allCompleted();
        mvc.perform(get("/").with(commission()))
                .andExpect(header().doesNotExist("Refresh"))
                .andExpect(content().string(containsString("Pubblica la configurazione")));
    }

    @Test
    void operationInTheWrongPhaseIsExplained() throws Exception {
        mvc.perform(send("/open")).andExpect(redirectedUrl("/"))
                .andExpect(flash().attribute("problem", "Operazione non consentita nella fase attuale."));
    }

    @Test
    void studentCannotChangeThePhase() throws Exception {
        mvc.perform(post("/open").with(oidcLogin()).with(csrf())).andExpect(status().isForbidden());
    }
}
