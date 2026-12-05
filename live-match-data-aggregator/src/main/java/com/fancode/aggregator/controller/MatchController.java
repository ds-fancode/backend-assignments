package com.fancode.aggregator.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
public class MatchController {

    private final JdbcTemplate jdbc;
    private final String primaryProvider;

    public MatchController(JdbcTemplate jdbc,
                           @Value("${app.primary-provider}") String primaryProvider) {
        this.jdbc = jdbc;
        this.primaryProvider = primaryProvider;
    }

    @GetMapping("/matches")
    public Map<String, Object> listMatches() {
        List<Map<String, Object>> matches = jdbc.queryForList("SELECT id, status FROM matches");

        List<Map<String, Object>> result = matches.stream().map(m -> {
            String matchId = (String) m.get("id");
            String provider = getPrimaryProvider(matchId);

            var snaps = jdbc.queryForList(
                    "SELECT runs, wickets, overs, innings FROM provider_snapshots WHERE match_id = ? AND provider = ?",
                    matchId, provider);

            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("id", matchId);
            entry.put("status", m.get("status"));

            if (!snaps.isEmpty()) {
                Map<String, Object> score = new LinkedHashMap<>();
                score.put("innings", snaps.get(0).get("innings"));
                score.put("runs", snaps.get(0).get("runs"));
                score.put("wickets", snaps.get(0).get("wickets"));
                score.put("overs", snaps.get(0).get("overs"));
                entry.put("score", score);
            } else {
                entry.put("score", null);
            }

            return entry;
        }).collect(Collectors.toList());

        return Map.of("matches", result);
    }

    @GetMapping("/matches/{id}")
    public ResponseEntity<Map<String, Object>> getMatch(@PathVariable String id) {
        var matches = jdbc.queryForList("SELECT id, status FROM matches WHERE id = ?", id);
        if (matches.isEmpty()) {
            return ResponseEntity.status(404).body(Map.of("error", "Match not found"));
        }

        Map<String, Object> match = matches.get(0);
        String provider = getPrimaryProvider(id);

        var snaps = jdbc.queryForList(
                "SELECT innings, runs, wickets, overs FROM provider_snapshots WHERE match_id = ? AND provider = ?",
                id, provider);

        var commCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM provider_commentary WHERE match_id = ? AND provider = ?",
                Integer.class, id, provider);

        var providers = jdbc.queryForList(
                "SELECT provider, provider_match_id, is_primary FROM provider_match_mapping WHERE match_id = ?", id);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", id);
        result.put("status", match.get("status"));

        if (!snaps.isEmpty()) {
            Map<String, Object> score = new LinkedHashMap<>();
            score.put("innings", snaps.get(0).get("innings"));
            score.put("runs", snaps.get(0).get("runs"));
            score.put("wickets", snaps.get(0).get("wickets"));
            score.put("overs", snaps.get(0).get("overs"));
            result.put("score", score);
        } else {
            result.put("score", null);
        }

        result.put("commentaryCount", commCount);
        result.put("providers", providers);
        return ResponseEntity.ok(result);
    }

    @GetMapping("/matches/{id}/score")
    public ResponseEntity<Map<String, Object>> getScore(@PathVariable String id) {
        var matches = jdbc.queryForList("SELECT id, status FROM matches WHERE id = ?", id);
        if (matches.isEmpty()) {
            return ResponseEntity.status(404).body(Map.of("error", "Match not found"));
        }

        String provider = getPrimaryProvider(id);
        var snaps = jdbc.queryForList(
                "SELECT status, innings, runs, wickets, overs FROM provider_snapshots WHERE match_id = ? AND provider = ?",
                id, provider);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", id);

        if (snaps.isEmpty()) {
            result.put("status", matches.get(0).get("status"));
            result.put("score", null);
        } else {
            result.put("status", snaps.get(0).get("status"));
            Map<String, Object> score = new LinkedHashMap<>();
            score.put("innings", snaps.get(0).get("innings"));
            score.put("runs", snaps.get(0).get("runs"));
            score.put("wickets", snaps.get(0).get("wickets"));
            score.put("overs", snaps.get(0).get("overs"));
            result.put("score", score);
        }

        return ResponseEntity.ok(result);
    }

    @GetMapping("/matches/{id}/commentary")
    public ResponseEntity<Map<String, Object>> getCommentary(@PathVariable String id) {
        var matches = jdbc.queryForList("SELECT id FROM matches WHERE id = ?", id);
        if (matches.isEmpty()) {
            return ResponseEntity.status(404).body(Map.of("error", "Match not found"));
        }

        String provider = getPrimaryProvider(id);
        var items = jdbc.queryForList(
                "SELECT ball_id, sequence, revision, innings, over_num, ball, text FROM provider_commentary WHERE match_id = ? AND provider = ? ORDER BY sequence ASC",
                id, provider);

        List<Map<String, Object>> commentary = items.stream().map(row -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("ballId", row.get("ball_id"));
            item.put("sequence", row.get("sequence"));
            item.put("revision", row.get("revision"));
            item.put("innings", row.get("innings"));
            item.put("over", row.get("over_num"));
            item.put("ball", row.get("ball"));
            item.put("text", row.get("text"));
            return item;
        }).collect(Collectors.toList());

        return ResponseEntity.ok(Map.of("id", id, "commentary", commentary));
    }

    private String getPrimaryProvider(String matchId) {
        return primaryProvider;
    }
}
