package com.fancode.aggregator.service;

import com.fancode.aggregator.dto.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class IngestionService {

    private final JdbcTemplate jdbc;
    private final String primaryProvider;

    public IngestionService(JdbcTemplate jdbc,
                            @Value("${app.primary-provider}") String primaryProvider) {
        this.jdbc = jdbc;
        this.primaryProvider = primaryProvider;
    }

    @Transactional
    public Map<String, Object> processWebhookEvent(WebhookEvent event) {
        Map<String, Object> result = new LinkedHashMap<>();

        // Idempotency: try to record delivery first
        try {
            jdbc.update("INSERT INTO delivery_log (provider, delivery_id) VALUES (?, ?)",
                    event.getProvider(), event.getDeliveryId());
        } catch (DuplicateKeyException e) {
            result.put("status", "already_processed");
            return result;
        }

        String matchId = resolveMatchId(event.getProvider(), event.getProviderMatchId());
        if (matchId == null) {
            result.put("status", "error");
            result.put("reason", "unknown_match");
            return result;
        }

        boolean snapshotApplied = false;
        boolean commentaryApplied = false;

        if (event.getSnapshot() != null) {
            snapshotApplied = applySnapshot(matchId, event.getProvider(), event.getSnapshot(), event.getOccurredAt());
        }
        if (event.getCommentary() != null) {
            commentaryApplied = applyCommentary(matchId, event.getProvider(), event.getCommentary(), event.getOccurredAt());
        }

        result.put("status", "accepted");
        result.put("snapshotApplied", snapshotApplied);
        result.put("commentaryApplied", commentaryApplied);
        return result;
    }

    @Transactional
    public boolean processPollScore(PollScoreResponse response) {
        String matchId = resolveMatchId(response.getProvider(), response.getProviderMatchId());
        if (matchId == null) return false;

        String occurredAt = response.getSnapshot().getAsOf();
        return applySnapshot(matchId, response.getProvider(), response.getSnapshot(), occurredAt);
    }

    @Transactional
    public void processPollCommentary(PollCommentaryResponse response) {
        String matchId = resolveMatchId(response.getProvider(), response.getProviderMatchId());
        if (matchId == null) return;

        for (CommentaryPayload item : response.getItems()) {
            applyCommentary(matchId, response.getProvider(), item, item.getOccurredAt());
        }
    }

    private String resolveMatchId(String provider, String providerMatchId) {
        var rows = jdbc.queryForList(
                "SELECT match_id FROM provider_match_mapping WHERE provider = ? AND provider_match_id = ?",
                provider, providerMatchId);
        return rows.isEmpty() ? null : (String) rows.get(0).get("match_id");
    }

    private boolean applySnapshot(String matchId, String provider, SnapshotPayload snapshot, String occurredAt) {
        var existing = jdbc.queryForList(
                "SELECT sequence, revision FROM provider_snapshots WHERE match_id = ? AND provider = ?",
                matchId, provider);

        if (!existing.isEmpty()) {
            int curSeq = (int) existing.get(0).get("sequence");
            int curRev = (int) existing.get(0).get("revision");

            if (snapshot.getSequence() > curSeq ||
                    (snapshot.getSequence() == curSeq && snapshot.getRevision() > curRev)) {
                jdbc.update(
                        "UPDATE provider_snapshots SET sequence=?, revision=?, status=?, innings=?, runs=?, wickets=?, overs=?, occurred_at=?, updated_at=CURRENT_TIMESTAMP WHERE match_id=? AND provider=?",
                        snapshot.getSequence(), snapshot.getRevision(), snapshot.getStatus(), snapshot.getInnings(),
                        snapshot.getRuns(), snapshot.getWickets(), snapshot.getOvers(), occurredAt,
                        matchId, provider);
                updateMatchStatus(matchId);
                return true;
            }
            return false;
        }

        jdbc.update(
                "INSERT INTO provider_snapshots (match_id, provider, sequence, revision, status, innings, runs, wickets, overs, occurred_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                matchId, provider, snapshot.getSequence(), snapshot.getRevision(), snapshot.getStatus(),
                snapshot.getInnings(), snapshot.getRuns(), snapshot.getWickets(), snapshot.getOvers(), occurredAt);
        updateMatchStatus(matchId);
        return true;
    }

    private boolean applyCommentary(String matchId, String provider, CommentaryPayload commentary, String occurredAt) {
        var existing = jdbc.queryForList(
                "SELECT revision FROM provider_commentary WHERE match_id = ? AND provider = ? AND ball_id = ?",
                matchId, provider, commentary.getBallId());

        if (!existing.isEmpty()) {
            int curRev = (int) existing.get(0).get("revision");
            if (commentary.getRevision() > curRev) {
                jdbc.update(
                        "UPDATE provider_commentary SET sequence=?, revision=?, innings=?, over_num=?, ball=?, text=?, occurred_at=?, updated_at=CURRENT_TIMESTAMP WHERE match_id=? AND provider=? AND ball_id=?",
                        commentary.getSequence(), commentary.getRevision(), commentary.getInnings(),
                        commentary.getOver(), commentary.getBall(), commentary.getText(), occurredAt,
                        matchId, provider, commentary.getBallId());
                return true;
            }
            return false;
        }

        jdbc.update(
                "INSERT INTO provider_commentary (match_id, provider, ball_id, sequence, revision, innings, over_num, ball, text, occurred_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                matchId, provider, commentary.getBallId(), commentary.getSequence(), commentary.getRevision(),
                commentary.getInnings(), commentary.getOver(), commentary.getBall(), commentary.getText(), occurredAt);
        return true;
    }

    private void updateMatchStatus(String matchId) {
        var snap = jdbc.queryForList(
                "SELECT status FROM provider_snapshots WHERE match_id = ? AND provider = ?",
                matchId, primaryProvider);

        if (!snap.isEmpty()) {
            jdbc.update("UPDATE matches SET status = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?",
                    snap.get(0).get("status"), matchId);
        }
    }
}
