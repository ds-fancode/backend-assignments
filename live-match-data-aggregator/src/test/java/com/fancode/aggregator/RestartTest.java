package com.fancode.aggregator;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:file:./data/test-restart-db;DB_CLOSE_ON_EXIT=TRUE",
        "app.provider-b-url=http://localhost:0",
        "app.poll-interval-ms=999999999"
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class RestartTest {

    @Autowired
    private MockMvc mvc;

    private final ObjectMapper mapper = new ObjectMapper();

    @AfterAll
    static void cleanup() {
        new File("./data/test-restart-db.mv.db").delete();
        new File("./data/test-restart-db.trace.db").delete();
    }

    @Test
    @Order(1)
    void ingestData_thenVerifyPersists() throws Exception {
        // Ingest two events
        mvc.perform(post("/webhook").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(event("d-persist-1",
                                snapshot(5, 1, "live", 1, 42, 3, "8.2"),
                                commentary("b-persist-1", 1, 1, 1, 8, 2, "Well played, four runs.")))))
                .andExpect(status().isOk());

        mvc.perform(post("/webhook").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(event("d-persist-2",
                                snapshot(6, 1, "live", 1, 46, 3, "8.3"),
                                commentary("b-persist-2", 2, 1, 1, 8, 3, "Driven for four more.")))))
                .andExpect(status().isOk());

        // Verify score
        mvc.perform(get("/matches/match-1001/score"))
                .andExpect(jsonPath("$.score.runs").value(46))
                .andExpect(jsonPath("$.score.wickets").value(3))
                .andExpect(jsonPath("$.score.overs").value("8.3"));

        // Verify commentary
        mvc.perform(get("/matches/match-1001/commentary"))
                .andExpect(jsonPath("$.commentary.length()").value(2))
                .andExpect(jsonPath("$.commentary[0].text").value("Well played, four runs."))
                .andExpect(jsonPath("$.commentary[1].text").value("Driven for four more."));

        // Verify match status
        mvc.perform(get("/matches"))
                .andExpect(jsonPath("$.matches[0].status").value("live"));

        // Verify duplicate detection still works
        mvc.perform(post("/webhook").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(event("d-persist-1",
                                snapshot(5, 1, "live", 1, 42, 3, "8.2"),
                                commentary("b-persist-1", 1, 1, 1, 8, 2, "Well played, four runs.")))))
                .andExpect(jsonPath("$.status").value("already_processed"));
    }

    private Map<String, Object> event(String deliveryId, Map<String, Object> snapshot, Map<String, Object> commentary) {
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("provider", "provider-a");
        e.put("deliveryId", deliveryId);
        e.put("occurredAt", "2026-10-22T14:00:00.000Z");
        e.put("providerMatchId", "a-match-1001");
        if (snapshot != null) e.put("snapshot", snapshot);
        if (commentary != null) e.put("commentary", commentary);
        return e;
    }

    private Map<String, Object> snapshot(int seq, int rev, String status, int innings, int runs, int wickets, String overs) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("sequence", seq); m.put("revision", rev); m.put("status", status);
        m.put("innings", innings); m.put("runs", runs); m.put("wickets", wickets); m.put("overs", overs);
        return m;
    }

    private Map<String, Object> commentary(String ballId, int seq, int rev, int innings, int over, int ball, String text) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("ballId", ballId); m.put("sequence", seq); m.put("revision", rev);
        m.put("innings", innings); m.put("over", over); m.put("ball", ball); m.put("text", text);
        return m;
    }
}
