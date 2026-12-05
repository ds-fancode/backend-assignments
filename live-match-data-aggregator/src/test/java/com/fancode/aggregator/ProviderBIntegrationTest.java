package com.fancode.aggregator;

import com.fancode.aggregator.dto.PollCommentaryResponse;
import com.fancode.aggregator.dto.PollScoreResponse;
import com.fancode.aggregator.mock.ProviderBServer;
import com.fancode.aggregator.service.IngestionService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:provbtest",
        "app.primary-provider=provider-b",
        "app.provider-b-url=http://localhost:0",
        "app.poll-interval-ms=999999999"
})
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class ProviderBIntegrationTest {

    @Autowired
    private IngestionService ingestionService;

    @Autowired
    private MockMvc mvc;

    private ProviderBServer providerB;
    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newHttpClient();

    @BeforeEach
    void startProviderB() throws Exception {
        providerB = new ProviderBServer(0);
        providerB.start();
    }

    @AfterEach
    void stopProviderB() {
        if (providerB != null) providerB.stop();
    }

    private void pollOnce() throws Exception {
        String baseUrl = "http://localhost:" + providerB.getPort();

        HttpResponse<String> scoreRes = httpClient.send(
                HttpRequest.newBuilder().uri(URI.create(baseUrl + "/provider/matches/b-match-1001/score")).build(),
                HttpResponse.BodyHandlers.ofString());
        if (scoreRes.statusCode() == 200) {
            ingestionService.processPollScore(mapper.readValue(scoreRes.body(), PollScoreResponse.class));
        }

        HttpResponse<String> commRes = httpClient.send(
                HttpRequest.newBuilder().uri(URI.create(baseUrl + "/provider/matches/b-match-1001/commentary")).build(),
                HttpResponse.BodyHandlers.ofString());
        if (commRes.statusCode() == 200) {
            ingestionService.processPollCommentary(mapper.readValue(commRes.body(), PollCommentaryResponse.class));
        }
    }

    @Test
    void initialPoll_ingestsScoreAndCommentary() throws Exception {
        pollOnce();

        mvc.perform(get("/matches/match-1001/score"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.score.runs").value(5))
                .andExpect(jsonPath("$.score.wickets").value(0));

        mvc.perform(get("/matches/match-1001/commentary"))
                .andExpect(jsonPath("$.commentary", hasSize(5)));
    }

    @Test
    void unchangedResponse_noDuplicates() throws Exception {
        pollOnce();
        // Step 1 = unchanged
        providerB.setStep(1);
        pollOnce();

        mvc.perform(get("/matches/match-1001/commentary"))
                .andExpect(jsonPath("$.commentary", hasSize(5)));
    }

    @Test
    void newerScore_updatesStoredData() throws Exception {
        pollOnce();
        providerB.setStep(2);
        pollOnce();

        mvc.perform(get("/matches/match-1001/score"))
                .andExpect(jsonPath("$.score.runs").value(12))
                .andExpect(jsonPath("$.score.overs").value("1.2"));

        mvc.perform(get("/matches/match-1001/commentary"))
                .andExpect(jsonPath("$.commentary", hasSize(7)));
    }

    @Test
    void stalePoll_doesNotOverwriteNewer() throws Exception {
        providerB.setStep(2);
        pollOnce();

        mvc.perform(get("/matches/match-1001/score"))
                .andExpect(jsonPath("$.score.runs").value(12));

        // Stale response
        providerB.setStep(3);
        pollOnce();

        mvc.perform(get("/matches/match-1001/score"))
                .andExpect(jsonPath("$.score.runs").value(12));
    }

    @Test
    void providerError_leavesLastGoodState() throws Exception {
        pollOnce();

        mvc.perform(get("/matches/match-1001/score"))
                .andExpect(jsonPath("$.score.runs").value(5));

        // Error step
        providerB.setStep(4);
        pollOnce();

        // Data unchanged
        mvc.perform(get("/matches/match-1001/score"))
                .andExpect(jsonPath("$.score.runs").value(5));

        mvc.perform(get("/matches/match-1001/commentary"))
                .andExpect(jsonPath("$.commentary", hasSize(5)));
    }
}
