package it.poliba.openurna.voting;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class VotingPageTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void healthIsPublic() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    @Test
    void pageTellsTheBrowserWhereToGo() throws Exception {
        mvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString("data-identity-server=\"http://localhost:8081\""),
                        containsString("data-ballot-box=\"http://localhost:8082\""),
                        containsString("data-bulletin-board=\"https://localhost:8083\""),
                        containsString("href=\"http://localhost:8081/voting-app\""))));
    }

    @Test
    void browserCanContactOnlyTheListedServers() throws Exception {
        mvc.perform(get("/")).andExpect(content().string(allOf(
                containsString("default-src &#39;self&#39;"),
                containsString("connect-src http://localhost:8081 http://localhost:8082 https://localhost:8083;"))));
    }

    @Test
    void receiptsAreSearchedOnlyOnTheBoard() throws Exception {
        mvc.perform(get("/receipts"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("connect-src https://localhost:8083;")));
    }

    @Test
    void blindingLibraryIsServedByTheApp() throws Exception {
        mvc.perform(get("/vendor/blindrsa-ts.js")).andExpect(status().isOk());
    }

    /** A cookie of this app would replace the session of the identity server on localhost. */
    @Test
    void appDoesNotCreateCookies() throws Exception {
        mvc.perform(get("/")).andExpect(header().doesNotExist("Set-Cookie"));
    }

    @Test
    void appDoesNotReceiveData() throws Exception {
        mvc.perform(post("/").content("token")).andExpect(status().isMethodNotAllowed());
    }
}
