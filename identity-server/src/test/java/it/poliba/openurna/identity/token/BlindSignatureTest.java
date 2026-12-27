package it.poliba.openurna.identity.token;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doReturn;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import it.poliba.openurna.identity.ElectorateCriteria;
import it.poliba.openurna.identity.TestDatabase;
import it.poliba.openurna.identity.board.VotingPhase;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest(properties = "KEYCLOAK_OIDC_SECRET=test-only")
@AutoConfigureMockMvc
@Import(TestDatabase.class)
@ActiveProfiles("dev")
class BlindSignatureTest {

    private static final String ELECTION = "demo-2026";
    private static final String PASSWORD = "test-only-password-of-at-least-32-characters";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private ElectionKeyService electionKeys;

    @Autowired
    private IssuedTokenRepository issuedTokens;

    @MockitoBean
    private ElectorateCriteria electorate;

    @MockitoSpyBean
    private VotingPhase votingPhase;

    @BeforeEach
    void clearIssuedTokens() {
        doReturn(true).when(votingPhase).isOpen(ELECTION);
        doReturn(Set.of("DEI")).when(electorate).departments();
        jdbc.sql("DELETE FROM issued_token").update();
    }

    private ResultActions requestSignature(String election, String studentId, String status, byte[] blinded)
            throws Exception {
        return mvc.perform(post("/elections/" + election + "/blind-signatures")
                .with(csrf())
                .with(oidcLogin().idToken(token -> token
                        .claim("student_id", studentId)
                        .claim("enrollment_status", status)
                        .claim("department", "DEI")))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"blindedMessage\":\"" + Base64.getEncoder().encodeToString(blinded) + "\"}"));
    }

    private static byte[] base64Field(ResultActions response, String field) throws Exception {
        String json = response.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return Base64.getDecoder().decode(JsonPath.<String>read(json, "$." + field));
    }

    private BlindingClient newClient() throws Exception {
        return new BlindingClient(base64Field(mvc.perform(get("/elections/demo-2026/token-key")), "publicKey"));
    }

    private int issuedCount() {
        return jdbc.sql("SELECT count(*) FROM issued_token").query(Integer.class).single();
    }

    @Test
    void eligibleStudentGetsAValidToken() throws Exception {
        BlindingClient client = newClient();
        byte[] blindSignature = base64Field(
                requestSignature(ELECTION, "100001", "active", client.blindedMessage()), "blindSignature");
        assertTrue(client.isValid(client.unblind(blindSignature)));
    }

    @Test
    void repeatedRequestGetsTheSameSignature() throws Exception {
        byte[] blinded = newClient().blindedMessage();
        byte[] first = base64Field(requestSignature(ELECTION, "100001", "active", blinded), "blindSignature");
        byte[] second = base64Field(requestSignature(ELECTION, "100001", "active", blinded), "blindSignature");
        assertArrayEquals(first, second);
        assertEquals(1, issuedCount());
    }

    @Test
    void secondTokenIsRefused() throws Exception {
        requestSignature(ELECTION, "100001", "active", newClient().blindedMessage()).andExpect(status().isOk());
        requestSignature(ELECTION, "100001", "active", newClient().blindedMessage())
                .andExpect(status().isConflict());
        requestSignature(ELECTION, "100002", "active", newClient().blindedMessage()).andExpect(status().isOk());
    }

    @Test
    void tokensAreIssuedOnlyWhileTheVoteIsOpen() throws Exception {
        doReturn(false).when(votingPhase).isOpen(ELECTION);
        requestSignature(ELECTION, "100001", "active", newClient().blindedMessage())
                .andExpect(status().isForbidden());
        assertEquals(0, issuedCount());
    }

    @Test
    void inactiveStudentIsRefused() throws Exception {
        requestSignature(ELECTION, "100003", "inactive", newClient().blindedMessage())
                .andExpect(status().isForbidden());
        assertEquals(0, issuedCount());
    }

    @Test
    void malformedMessageDoesNotUseUpTheToken() throws Exception {
        requestSignature(ELECTION, "100001", "active", new byte[10]).andExpect(status().isBadRequest());
        assertEquals(0, issuedCount());
    }

    @Test
    void unknownElectionIsRefused() throws Exception {
        requestSignature("other", "100001", "active", newClient().blindedMessage())
                .andExpect(status().isNotFound());
    }

    @Test
    void requestWithoutCsrfTokenIsRefused() throws Exception {
        mvc.perform(post("/elections/demo-2026/blind-signatures").with(oidcLogin()))
                .andExpect(status().isForbidden());
    }

    @Test
    void simultaneousRequestsIssueOnlyOneToken() throws Exception {
        List<Callable<Boolean>> requests = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            byte[] message = {(byte) i};
            requests.add(() -> issuedTokens.register(ELECTION, "100001", message));
        }
        int accepted = 0;
        try (ExecutorService executor = Executors.newFixedThreadPool(requests.size())) {
            for (Future<Boolean> result : executor.invokeAll(requests)) {
                accepted += result.get() ? 1 : 0;
            }
        }
        assertEquals(1, accepted);
        assertEquals(1, issuedCount());
    }

    @Test
    void keySurvivesARestartAndNeedsThePassword() {
        byte[] publicKey = electionKeys.publicKey(ELECTION);
        assertArrayEquals(publicKey, new ElectionKeyService(jdbc, ELECTION, PASSWORD).publicKey(ELECTION));
        assertThrows(IllegalStateException.class,
                () -> new ElectionKeyService(jdbc, ELECTION, "another-password-of-at-least-32-characters"));
    }
}
