package it.poliba.openurna.commission.tally;

import it.poliba.openurna.commission.nodes.FakeNodes;
import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.bulletin.payload.ConfigPayload;
import it.poliba.openurna.core.bulletin.payload.SealHashPayload;
import it.poliba.openurna.core.election.ElectionPhase;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.io.IOException;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

/** The pages of the commission from the closing of the vote to the results. */
@SpringBootTest(properties = "KEYCLOAK_PANEL_SECRET=test-only")
@AutoConfigureMockMvc
class TallyPagesTest {

    @TestConfiguration
    static class Board {
        @Bean
        @Primary
        FakeBoard fakeBoard() {
            return new FakeBoard();
        }
    }

    private static FakeNodes nodes;

    @Autowired
    private MockMvc mvc;
    @Autowired
    private FakeBoard board;
    private SampleTally sample;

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
    void voteIsClosed() {
        board.entries.clear();
        sample = new SampleTally(board);
        sample.voteAndSeal(4);
    }

    private ResultActions page(String text) throws Exception {
        return mvc.perform(get("/").with(oidcLogin().authorities(() -> "ROLE_COMMISSION")))
                .andExpect(content().string(containsString(text)));
    }

    private void send(String path, String problem) throws Exception {
        mvc.perform(post(path).with(oidcLogin().authorities(() -> "ROLE_COMMISSION")).with(csrf()))
                .andExpect(redirectedUrl("/")).andExpect(flash().attribute("problem", problem));
    }

    private void confirm(int node, String hash) {
        long sequence = board.latest(EntryType.SEAL).orElseThrow().sequence();
        nodes.seals[node - 1] = new SealHashPayload("demo-2026", node, sequence, hash);
    }

    @Test
    void fromTheClosingToTheResults() throws Exception {
        nodes.seals[0] = null;
        nodes.seals[1] = null;
        nodes.seals[2] = null;
        page("Sigillo non ancora ricevuto").andExpect(header().string("Refresh", "5"));
        send("/tally", "Operazione non consentita nella fase attuale.");

        confirm(1, sample.sealHash());
        confirm(3, sample.sealHash());
        page("Avvia lo scrutinio").andExpect(header().doesNotExist("Refresh"));
        send("/tally", null);

        page("In attesa della conferma dello scrutatore").andExpect(header().string("Refresh", "5"));
        send("/results", "Servono le decifrature valide di almeno 2 scrutatori.");
        assertTrue(board.latest(EntryType.RESULT).isEmpty());

        sample.decrypt(1, 3);
        page("Conta i voti e pubblica i risultati").andExpect(header().doesNotExist("Refresh"));
        send("/results", null);

        page("Risultati pubblicati").andExpect(content().string(containsString("Seggio assegnato")));
        assertEquals(EntryType.RESULT, board.entries.get(board.entries.size() - 2).type());
        assertEquals(ElectionPhase.PUBLISHED, board.currentElection().orElseThrow().phase());
        send("/results", "Operazione non consentita nella fase attuale.");
    }

    @Test
    void oneDifferentBoardStopsTheTally() throws Exception {
        confirm(1, sample.sealHash());
        confirm(2, "another-hash");
        confirm(3, sample.sealHash());

        page("Vede una bacheca diversa").andExpect(content().string(not(containsString("Avvia lo scrutinio"))));
        send("/tally", "Operazione non consentita nella fase attuale.");
        assertEquals(ElectionPhase.CLOSED, board.currentElection().orElseThrow().phase());
    }

    @Test
    void beforeTheSealThePageWaits() throws Exception {
        board.entries.removeLast();

        page("poi sigilla la bacheca").andExpect(header().string("Refresh", "5"));
        send("/tally", "L'urna non ha ancora sigillato la bacheca.");
    }

    @Test
    void missingDataAreExplainedOnThePage() throws Exception {
        board.entries.clear();
        board.publish(EntryType.CONFIG, new ConfigPayload(SampleTally.CONFIG, new byte[0], null));
        sample.changePhase(ElectionPhase.TALLYING);

        page("Nella configurazione mancano i dati degli scrutatori.");
    }
}
