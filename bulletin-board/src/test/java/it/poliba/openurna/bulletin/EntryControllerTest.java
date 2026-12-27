package it.poliba.openurna.bulletin;

import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.bulletin.payload.BulletinJson;
import it.poliba.openurna.core.bulletin.payload.ConfigPayload;
import it.poliba.openurna.core.bulletin.payload.PartialDecryptionPayload;
import it.poliba.openurna.core.election.ElectionConfig;
import it.poliba.openurna.core.election.ElectoralList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class EntryControllerTest {

    private static final byte[] CONFIG = BulletinJson.write(new ConfigPayload(
            new ElectionConfig("demo-2026", "Consiglio DEI", List.of("DEI"),
                    List.of(new ElectoralList("lista-1", "Lista A", List.of())), 1,
                    Instant.parse("2027-03-01T08:00:00Z"), Instant.parse("2027-03-02T18:00:00Z"), "LIST_PLURALITY"),
            new byte[] {1, 2, 3}, null));

    private MockMvc mvc;

    @BeforeEach
    void emptyBoard() {
        DataSource database = TestDatabase.newBoard();
        EntryRepository repository = new EntryRepository(JdbcClient.create(database));
        BulletinBoardService board = new BulletinBoardService(repository, new EntryRules(repository),
                new TransactionTemplate(new DataSourceTransactionManager(database)),
                data -> new byte[] {1}, Clock.systemUTC());
        mvc = MockMvcBuilders.standaloneSetup(new EntryController(board, new LocalSenderAuthenticator())).build();
    }

    private void postAndExpect(String type, byte[] json, int status) throws Exception {
        mvc.perform(post("/entries/" + type).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().is(status));
    }

    @Test
    void publishedEntryCanBeReadBack() throws Exception {
        postAndExpect("CONFIG", CONFIG, 200);

        mvc.perform(get("/entries/latest").param("type", "CONFIG"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sequence").value(0))
                .andExpect(jsonPath("$.sender").value("commission-panel"))
                .andExpect(jsonPath("$.payload").value(Base64.getEncoder().encodeToString(CONFIG)));
        mvc.perform(get("/entries").param("from", "0"))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].type").value("CONFIG"));
        mvc.perform(get("/entries/head")).andExpect(jsonPath("$.sequence").value(0));
    }

    @Test
    void emptyBoardAnswersWithEmptyLists() throws Exception {
        mvc.perform(get("/entries")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/receipts")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/entries/head")).andExpect(status().isNotFound());
        mvc.perform(get("/entries/latest").param("type", "SEAL")).andExpect(status().isNotFound());
    }

    @Test
    void refusalsHaveTheAgreedStatus() throws Exception {
        postAndExpect("SEAL", "{}".getBytes(StandardCharsets.UTF_8), 400);
        postAndExpect("OTHER", CONFIG, 400);
        postAndExpect("PHASE_CHANGE", "{\"electionId\":\"demo-2026\",\"phase\":\"OPEN\"}"
                .getBytes(StandardCharsets.UTF_8), 409);
    }

    @Test
    void localSenderOfAPartialDecryptionIsTheNode() {
        byte[] json = BulletinJson.write(new PartialDecryptionPayload("demo-2026", 2, "hash", List.of()));
        assertEquals("scrutineer-2",
                new LocalSenderAuthenticator().authenticate(null, EntryType.PARTIAL_DECRYPTION, json, null).name());
    }
}