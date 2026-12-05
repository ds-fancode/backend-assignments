package com.fancode.aggregator;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:testdb",
        "app.provider-b-url=http://localhost:0",
        "app.poll-interval-ms=999999999"
})
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class IngestionTest {

    @Autowired
    private MockMvc mvc;

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void orderedIngestion_updatesScoreAndCommentary() throws Exception {
        postWebhook(event("d-1", snapshot(1, 1, "live", 1, 4, 0, "0.1"),
                commentary("b1", 1, 1, 1, 0, 1, "four")));
        postWebhook(event("d-2", snapshot(2, 1, "live", 1, 4, 1, "0.2"),
                commentary("b2", 2, 1, 1, 0, 2, "out")));

        mvc.perform(get("/matches/match-1001/score"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.score.runs").value(4))
                .andExpect(jsonPath("$.score.wickets").value(1))
                .andExpect(jsonPath("$.score.overs").value("0.2"));

        mvc.perform(get("/matches/match-1001/commentary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.commentary", hasSize(2)))
                .andExpect(jsonPath("$.commentary[0].ballId").value("b1"))
                .andExpect(jsonPath("$.commentary[1].ballId").value("b2"));
    }

    @Test
    void duplicateDelivery_leavesStateUnchanged() throws Exception {
        Map<String, Object> ev = event("d-dup", snapshot(1, 1, "live", 1, 4, 0, "0.1"),
                commentary("b1", 1, 1, 1, 0, 1, "four"));

        mvc.perform(post("/webhook").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(ev)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("accepted"));

        mvc.perform(post("/webhook").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(ev)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("already_processed"));

        mvc.perform(get("/matches/match-1001/commentary"))
                .andExpect(jsonPath("$.commentary", hasSize(1)));
    }

    @Test
    void olderSnapshotAfterNewer_keepsNewerScore_insertsLateBall() throws Exception {
        // ball 1
        postWebhook(event("d-1", snapshot(1, 1, "live", 1, 4, 0, "0.4"),
                commentary("b1", 1, 1, 1, 0, 1, "four")));
        // ball 2
        postWebhook(event("d-2", snapshot(2, 1, "live", 1, 4, 1, "0.5"),
                commentary("b2", 2, 1, 1, 0, 2, "out")));
        // ball 4 arrives before ball 3
        postWebhook(event("d-4", snapshot(4, 1, "live", 1, 10, 1, "1.1"),
                commentary("b4", 4, 1, 1, 1, 1, "boundary")));
        // ball 3 arrives late with older snapshot
        postWebhook(event("d-3", snapshot(3, 1, "live", 1, 8, 1, "1.0"),
                commentary("b3", 3, 1, 1, 0, 6, "single")));

        // Score should still be from snapshot (4,1) = 10/1
        mvc.perform(get("/matches/match-1001/score"))
                .andExpect(jsonPath("$.score.runs").value(10))
                .andExpect(jsonPath("$.score.wickets").value(1));

        // Commentary should have all 4 balls in sequence order
        mvc.perform(get("/matches/match-1001/commentary"))
                .andExpect(jsonPath("$.commentary", hasSize(4)))
                .andExpect(jsonPath("$.commentary[0].ballId").value("b1"))
                .andExpect(jsonPath("$.commentary[1].ballId").value("b2"))
                .andExpect(jsonPath("$.commentary[2].ballId").value("b3"))
                .andExpect(jsonPath("$.commentary[3].ballId").value("b4"));
    }

    // --- Commentary correction ---

    @Test
    void commentaryCorrection_higherRevisionReplacesText() throws Exception {
        postWebhook(event("d-1", snapshot(1, 1, "live", 1, 4, 1, "0.2"),
                commentary("b2", 2, 1, 1, 0, 2, "out")));

        // Correction: same ballId, higher revision
        postWebhook(eventCommentaryOnly("d-5",
                commentary("b2", 2, 2, 1, 0, 2, "out, review stays out")));

        mvc.perform(get("/matches/match-1001/commentary"))
                .andExpect(jsonPath("$.commentary", hasSize(1)))
                .andExpect(jsonPath("$.commentary[0].text").value("out, review stays out"))
                .andExpect(jsonPath("$.commentary[0].revision").value(2));
    }

    @Test
    void commentaryCorrection_equalOrLowerRevisionIgnored() throws Exception {
        postWebhook(event("d-1", null,
                commentary("b1", 1, 2, 1, 0, 1, "corrected text")));

        // Same revision — ignored
        postWebhook(event("d-2", null,
                commentary("b1", 1, 2, 1, 0, 1, "should not appear")));

        // Lower revision — ignored
        postWebhook(event("d-3", null,
                commentary("b1", 1, 1, 1, 0, 1, "old text")));

        mvc.perform(get("/matches/match-1001/commentary"))
                .andExpect(jsonPath("$.commentary[0].text").value("corrected text"));
    }

    // --- Snapshot ordering ---

    @Test
    void sameSnapshotTuple_notApplied() throws Exception {
        postWebhook(event("d-1", snapshot(4, 1, "live", 1, 10, 1, "1.1"), null));
        postWebhook(event("d-2", snapshot(4, 1, "live", 1, 999, 9, "99.9"), null));

        mvc.perform(get("/matches/match-1001/score"))
                .andExpect(jsonPath("$.score.runs").value(10));
    }

    @Test
    void higherRevisionSameSequence_applied() throws Exception {
        postWebhook(event("d-1", snapshot(4, 1, "live", 1, 10, 1, "0.4"), null));
        postWebhook(event("d-2", snapshot(4, 2, "live", 1, 11, 1, "0.4"), null));

        mvc.perform(get("/matches/match-1001/score"))
                .andExpect(jsonPath("$.score.runs").value(11));
    }

    // --- Unknown match ---

    @Test
    void unknownProviderMatchId_returns404() throws Exception {
        Map<String, Object> ev = event("d-1", snapshot(1, 1, "live", 1, 4, 0, "0.1"), null);
        ev.put("providerMatchId", "a-match-9999");

        mvc.perform(post("/webhook").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(ev)))
                .andExpect(status().isNotFound());
    }

    @Test
    void unknownClientMatchId_returns404() throws Exception {
        mvc.perform(get("/matches/nonexistent")).andExpect(status().isNotFound());
        mvc.perform(get("/matches/nonexistent/score")).andExpect(status().isNotFound());
        mvc.perform(get("/matches/nonexistent/commentary")).andExpect(status().isNotFound());
    }

    // --- Empty state ---

    @Test
    void scoreIsNull_beforeAnyData() throws Exception {
        mvc.perform(get("/matches/match-1001/score"))
                .andExpect(jsonPath("$.score").isEmpty());
    }

    @Test
    void commentaryIsEmpty_beforeAnyData() throws Exception {
        mvc.perform(get("/matches/match-1001/commentary"))
                .andExpect(jsonPath("$.commentary", hasSize(0)));
    }

    // --- Helpers ---

    private void postWebhook(Map<String, Object> event) throws Exception {
        mvc.perform(post("/webhook")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(event)))
                .andExpect(status().isOk());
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

    private Map<String, Object> eventCommentaryOnly(String deliveryId, Map<String, Object> commentary) {
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("provider", "provider-a");
        e.put("deliveryId", deliveryId);
        e.put("occurredAt", "2026-10-22T14:00:00.000Z");
        e.put("providerMatchId", "a-match-1001");
        e.put("commentary", commentary);
        return e;
    }

    private Map<String, Object> snapshot(int seq, int rev, String status, int innings, int runs, int wickets, String overs) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("sequence", seq);
        m.put("revision", rev);
        m.put("status", status);
        m.put("innings", innings);
        m.put("runs", runs);
        m.put("wickets", wickets);
        m.put("overs", overs);
        return m;
    }

    private Map<String, Object> commentary(String ballId, int seq, int rev, int innings, int over, int ball, String text) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("ballId", ballId);
        m.put("sequence", seq);
        m.put("revision", rev);
        m.put("innings", innings);
        m.put("over", over);
        m.put("ball", ball);
        m.put("text", text);
        return m;
    }
}
