package it.poliba.openurna.ballotbox;

import it.poliba.openurna.ballotbox.storage.ElectionRepository;
import it.poliba.openurna.core.bulletin.payload.BulletinJson;
import it.poliba.openurna.core.bulletin.payload.VotePayload;
import it.poliba.openurna.core.crypto.EncryptedBallot;
import it.poliba.openurna.core.crypto.VotingToken;
import it.poliba.openurna.core.election.ElectionPhase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.nio.charset.StandardCharsets;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestDatabase.class)
class BallotControllerTest {

    private static final String VOTING_APP = "http://localhost:8087";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ElectionRepository elections;
    @Autowired
    private JdbcClient jdbc;

    @BeforeEach
    void openElection() {
        jdbc.sql("TRUNCATE election CASCADE").update();
        elections.save(SampleBallots.election(ElectionPhase.OPEN));
    }

    private ResultActions send(byte[] json) throws Exception {
        return mvc.perform(post("/ballots").header("Origin", VOTING_APP)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private ResultActions send(EncryptedBallot ballot, VotingToken token) throws Exception {
        return send(BulletinJson.write(new VotePayload(ballot, token)));
    }

    @Test
    void voteGetsAReceipt() throws Exception {
        VotingToken token = SampleBallots.token();
        EncryptedBallot ballot = SampleBallots.validBallot(token);

        for (int i = 0; i < 2; i++) {
            send(ballot, token)
                    .andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control", "no-store"))
                    .andExpect(header().string("Access-Control-Allow-Origin", VOTING_APP))
                    .andExpect(header().doesNotExist("Access-Control-Allow-Credentials"))
                    .andExpect(jsonPath("$.electionId").value("demo-2026"))
                    .andExpect(jsonPath("$.ballotHash").value(ballot.receiptHash()));
        }
    }

    @Test
    void refusalsSayTheReason() throws Exception {
        VotingToken token = SampleBallots.token();
        send(SampleBallots.validBallot(token), token).andExpect(status().isOk());

        send(SampleBallots.validBallot(token), token)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.reason").value("TOKEN_ALREADY_USED"));
        send(SampleBallots.ballot(), SampleBallots.token(SampleBallots.newKey()))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.reason").value("INVALID_TOKEN"));
        send(SampleBallots.ballot(), SampleBallots.token())
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.reason").value("MALFORMED_BALLOT"));

        elections.advancePhase("demo-2026", ElectionPhase.CLOSED);
        send(SampleBallots.ballot(), SampleBallots.token())
                .andExpect(status().isConflict()).andExpect(jsonPath("$.reason").value("ELECTION_NOT_OPEN"));
    }

    @Test
    void unreadableBodiesAreRefused() throws Exception {
        for (String json : new String[] {"", "null", "[]", "{}", "{\"ballot\":null,\"token\":null}", "not json"}) {
            send(json.getBytes(StandardCharsets.UTF_8))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().json("{\"reason\":\"MALFORMED_BALLOT\"}"));
        }
        send(new byte[BallotController.MAX_BYTES + 1]).andExpect(status().isContentTooLarge());
    }

    @Test
    void onlyTheVotingAppCanCallFromABrowser() throws Exception {
        mvc.perform(options("/ballots").header("Origin", VOTING_APP)
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "content-type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", VOTING_APP));

        mvc.perform(options("/ballots").header("Origin", "http://localhost:8081")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden());
    }
}
