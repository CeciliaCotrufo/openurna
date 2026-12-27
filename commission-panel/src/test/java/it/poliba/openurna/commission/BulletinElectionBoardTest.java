package it.poliba.openurna.commission;

import it.poliba.openurna.commission.nodes.KeyGenerationService;
import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.bulletin.client.BulletinBoard;
import it.poliba.openurna.core.bulletin.client.BulletinBoardException;
import it.poliba.openurna.core.bulletin.payload.BallotBoxKey;
import it.poliba.openurna.core.bulletin.payload.BulletinJson;
import it.poliba.openurna.core.bulletin.client.PublishedElection;
import it.poliba.openurna.core.bulletin.payload.ConfigPayload;
import it.poliba.openurna.core.bulletin.payload.ElectionKeys;
import it.poliba.openurna.core.bulletin.payload.PhaseChangePayload;
import it.poliba.openurna.core.bulletin.payload.ScrutineerKey;
import it.poliba.openurna.core.election.ElectionConfig;
import it.poliba.openurna.core.election.ElectionPhase;
import it.poliba.openurna.core.election.ElectoralList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.ResourceAccessException;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static it.poliba.openurna.core.crypto.GroupParameters.G;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "KEYCLOAK_PANEL_SECRET=test-only")
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class BulletinElectionBoardTest {

    private static final ElectionConfig CONFIG = new ElectionConfig("demo-2026", "Consiglio DEI", List.of("DEI"),
            List.of(new ElectoralList("lista-1", "Lista A", List.of())), 1,
            Instant.parse("2027-03-01T08:00:00Z"), Instant.parse("2027-03-02T18:00:00Z"), "LIST_PLURALITY");
    private static final byte[] TOKEN_KEY = {1, 2, 3};
    private static final ElectionKeys KEYS = new ElectionKeys(G, 1, List.of(new ScrutineerKey(1, G, List.of(G), null)));

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ElectionPanelService service;
    @MockitoBean
    private BulletinBoard board;
    @MockitoBean
    private TokenKeyClient tokenKeys;
    @MockitoBean
    private BallotBoxKeys ballotBoxes;
    @MockitoBean
    private KeyGenerationService keyGeneration;

    @BeforeEach
    void draftIsReady() {
        when(tokenKeys.tokenKey("demo-2026")).thenReturn(TOKEN_KEY);
        when(keyGeneration.keys("demo-2026")).thenReturn(KEYS);
        service.configure(CONFIG);
    }

    private void send(String path, String problem) throws Exception {
        mvc.perform(post(path).with(oidcLogin().authorities(() -> "ROLE_COMMISSION")).with(csrf()))
                .andExpect(redirectedUrl("/"))
                .andExpect(flash().attribute("problem", problem));
    }

    @Test
    void configIsPublishedWithAllTheKeys() throws Exception {
        List<BallotBoxKey> receipts = List.of(new BallotBoxKey("ballot-box-1", new byte[] {4, 5, 6}));
        when(ballotBoxes.read()).thenReturn(receipts);

        send("/configuration/publish", null);

        verify(board).publish(eq(EntryType.CONFIG), argThat(
                payload -> Arrays.equals(
                        BulletinJson.write(ConfigPayload.complete(CONFIG, TOKEN_KEY, KEYS, receipts)),
                        BulletinJson.write(payload))));
    }

    @Test
    void phaseIsReadFromTheBoardAndTheNextOneIsPublished() throws Exception {
        when(board.currentElection()).thenReturn(Optional.of(
                new PublishedElection(new ConfigPayload(CONFIG, TOKEN_KEY, null), ElectionPhase.OPEN)));

        send("/close", null);

        verify(board).publish(EntryType.PHASE_CHANGE, new PhaseChangePayload("demo-2026", ElectionPhase.CLOSED));
    }

    @Test
    void withoutTheTokenKeyNothingIsPublished() throws Exception {
        when(tokenKeys.tokenKey("demo-2026")).thenThrow(new ResourceAccessException("no answer"));

        send("/configuration/publish", "Il server identità non ha dato la chiave dei gettoni. "
                + "Controlla l'identificativo dell'elezione e riprova.");

        verify(board, never()).publish(any(), any());
    }

    @Test
    void missingBoardIsExplained() throws Exception {
        when(board.currentElection()).thenThrow(mock(BulletinBoardException.class));

        mvc.perform(get("/").with(oidcLogin().authorities(() -> "ROLE_COMMISSION")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().string(containsString("La bacheca non risponde")));
    }
}
