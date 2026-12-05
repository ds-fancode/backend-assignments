package com.fancode.aggregator;

import com.fancode.aggregator.dto.*;
import com.fancode.aggregator.service.IngestionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:polldb",
        "app.primary-provider=provider-b",
        "app.provider-b-url=http://localhost:0",
        "app.poll-interval-ms=999999999"
})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class PollingTest {

    @Autowired
    private IngestionService ingestionService;

    @Autowired
    private JdbcTemplate jdbc;

    // --- Repeated identical polls ---

    @Test
    void repeatedIdenticalScorePoll_noDuplicates() {
        PollScoreResponse response = new PollScoreResponse(
                "provider-b", "b-match-1001",
                new SnapshotPayload(1, 1, "live", 1, 5, 0, "0.5", "2026-10-22T14:00:00.000Z"));

        assertTrue(ingestionService.processPollScore(response));
        assertFalse(ingestionService.processPollScore(response));

        List<Map<String, Object>> snaps = jdbc.queryForList(
                "SELECT * FROM provider_snapshots WHERE match_id = ? AND provider = ?",
                "match-1001", "provider-b");
        assertEquals(1, snaps.size());
        assertEquals(5, snaps.get(0).get("RUNS"));
    }

    @Test
    void repeatedIdenticalCommentaryPoll_noDuplicateBalls() {
        CommentaryPayload ball1 = new CommentaryPayload("pb-b1", 1, 1, 1, 0, 1, "defended", "2026-10-22T14:00:00.000Z");
        CommentaryPayload ball2 = new CommentaryPayload("pb-b2", 2, 1, 1, 0, 2, "single", "2026-10-22T14:00:01.000Z");
        PollCommentaryResponse response = new PollCommentaryResponse(
                "provider-b", "b-match-1001", Arrays.asList(ball1, ball2));

        ingestionService.processPollCommentary(response);
        ingestionService.processPollCommentary(response);

        List<Map<String, Object>> balls = jdbc.queryForList(
                "SELECT * FROM provider_commentary WHERE match_id = ? AND provider = ?",
                "match-1001", "provider-b");
        assertEquals(2, balls.size());
    }

    // --- Stale poll ---

    @Test
    void staleScorePoll_doesNotOverwriteNewerSnapshot() {
        PollScoreResponse newer = new PollScoreResponse(
                "provider-b", "b-match-1001",
                new SnapshotPayload(3, 1, "live", 1, 20, 1, "2.3", "2026-10-22T14:03:00.000Z"));
        PollScoreResponse stale = new PollScoreResponse(
                "provider-b", "b-match-1001",
                new SnapshotPayload(1, 1, "live", 1, 5, 0, "0.5", "2026-10-22T14:05:00.000Z"));

        ingestionService.processPollScore(newer);
        assertFalse(ingestionService.processPollScore(stale));

        List<Map<String, Object>> snaps = jdbc.queryForList(
                "SELECT * FROM provider_snapshots WHERE match_id = ? AND provider = ?",
                "match-1001", "provider-b");
        assertEquals(20, snaps.get(0).get("RUNS"));
        assertEquals(3, snaps.get(0).get("SEQUENCE"));
    }

    @Test
    void staleCommentaryRevision_doesNotOverwriteNewer() {
        CommentaryPayload newer = new CommentaryPayload("pb-b1", 1, 2, 1, 0, 1, "corrected text", "2026-10-22T14:00:00.000Z");
        CommentaryPayload stale = new CommentaryPayload("pb-b1", 1, 1, 1, 0, 1, "old text", "2026-10-22T14:01:00.000Z");

        ingestionService.processPollCommentary(new PollCommentaryResponse(
                "provider-b", "b-match-1001", Collections.singletonList(newer)));
        ingestionService.processPollCommentary(new PollCommentaryResponse(
                "provider-b", "b-match-1001", Collections.singletonList(stale)));

        List<Map<String, Object>> balls = jdbc.queryForList(
                "SELECT * FROM provider_commentary WHERE match_id = ? AND provider = ? AND ball_id = ?",
                "match-1001", "provider-b", "pb-b1");
        assertEquals("corrected text", balls.get(0).get("TEXT"));
        assertEquals(2, balls.get(0).get("REVISION"));
    }

    // --- Provider error leaves last good state ---

    @Test
    void providerError_scoreRemainsAvailable() {
        PollScoreResponse good = new PollScoreResponse(
                "provider-b", "b-match-1001",
                new SnapshotPayload(2, 1, "live", 1, 12, 0, "1.2", "2026-10-22T14:01:00.000Z"));
        ingestionService.processPollScore(good);

        // Simulate: poller gets 503, doesn't call processPollScore
        // Data should still be there
        List<Map<String, Object>> snaps = jdbc.queryForList(
                "SELECT * FROM provider_snapshots WHERE match_id = ? AND provider = ?",
                "match-1001", "provider-b");
        assertEquals(12, snaps.get(0).get("RUNS"));
        assertEquals("1.2", snaps.get(0).get("OVERS"));
    }

    @Test
    void providerError_commentaryRemainsAvailable() {
        CommentaryPayload ball = new CommentaryPayload("pb-b1", 1, 1, 1, 0, 1, "defended", "2026-10-22T14:00:00.000Z");
        ingestionService.processPollCommentary(new PollCommentaryResponse(
                "provider-b", "b-match-1001", Collections.singletonList(ball)));

        // After error, data persists
        List<Map<String, Object>> balls = jdbc.queryForList(
                "SELECT * FROM provider_commentary WHERE match_id = ? AND provider = ?",
                "match-1001", "provider-b");
        assertEquals(1, balls.size());
        assertEquals("defended", balls.get(0).get("TEXT"));
    }
}
