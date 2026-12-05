package com.fancode.aggregator.mock;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ProviderARunner {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    static List<Map<String, Object>> buildScenarios() {
        return List.of(
                // 1. Ordered delivery: first ball
                event("d-1001", "2026-10-22T14:00:01.000Z",
                        snapshot(1, 1, "live", 1, 4, 0, "0.1"),
                        commentary("pa-inn1-0.1", 1, 1, 1, 0, 1, "Cracking cover drive for four!")),
                // 2. Ordered delivery: second ball
                event("d-1002", "2026-10-22T14:00:30.000Z",
                        snapshot(2, 1, "live", 1, 4, 1, "0.2"),
                        commentary("pa-inn1-0.2", 2, 1, 1, 0, 2, "Clean bowled! Middle stump uprooted.")),
                // 3. Repeated deliveryId (duplicate of d-1002)
                event("d-1002", "2026-10-22T14:00:30.000Z",
                        snapshot(2, 1, "live", 1, 4, 1, "0.2"),
                        commentary("pa-inn1-0.2", 2, 1, 1, 0, 2, "Clean bowled! Middle stump uprooted.")),
                // 4. Out-of-order: ball 4 arrives before ball 3
                event("d-1004", "2026-10-22T14:01:30.000Z",
                        snapshot(4, 1, "live", 1, 10, 1, "0.4"),
                        commentary("pa-inn1-0.4", 4, 1, 1, 0, 4, "Pulled hard for four to deep square!")),
                // 5. Delayed delivery: ball 3 arrives late, snapshot is older
                event("d-1003", "2026-10-22T14:01:00.000Z",
                        snapshot(3, 1, "live", 1, 6, 1, "0.3"),
                        commentary("pa-inn1-0.3", 3, 1, 1, 0, 3, "Pushed to mid-on for two runs.")),
                // 6. Correction: revise ball 2 commentary (higher revision)
                eventCommentaryOnly("d-1005", "2026-10-22T14:02:00.000Z",
                        commentary("pa-inn1-0.2", 2, 2, 1, 0, 2, "Clean bowled! Middle stump uprooted. Review: out confirmed.")),
                // 7. Score correction via higher revision
                eventSnapshotOnly("d-1006", "2026-10-22T14:02:30.000Z",
                        snapshot(4, 2, "live", 1, 11, 1, "0.4")),
                // 8. More play
                event("d-1007", "2026-10-22T14:03:00.000Z",
                        snapshot(5, 1, "live", 1, 15, 1, "0.5"),
                        commentary("pa-inn1-0.5", 5, 1, 1, 0, 5, "Lofted over mid-off for four!")),
                // 9. Status change to innings_break
                eventSnapshotOnly("d-1008", "2026-10-22T14:10:00.000Z",
                        snapshot(6, 1, "innings_break", 1, 150, 10, "20.0"))
        );
    }

    public static void main(String[] args) throws Exception {
        String webhookUrl = args.length > 0 ? args[0] : "http://localhost:8080/webhook";
        List<Map<String, Object>> scenarios = buildScenarios();

        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();

        System.out.printf("[provider-a] sending %d events to %s%n", scenarios.size(), webhookUrl);

        for (int i = 0; i < scenarios.size(); i++) {
            Map<String, Object> event = scenarios.get(i);
            System.out.printf("[provider-a] sending event %d/%d: deliveryId=%s%n",
                    i + 1, scenarios.size(), event.get("deliveryId"));

            String json = MAPPER.writeValueAsString(event);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(webhookUrl))
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofSeconds(5))
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();

            try {
                HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
                System.out.printf("  -> %d: %s%n", response.statusCode(), response.body());
            } catch (Exception e) {
                System.out.printf("  -> ERROR: %s%n", e.getMessage());
            }

            Thread.sleep(200);
        }

        System.out.println("[provider-a] all events sent");
    }

    private static Map<String, Object> event(String deliveryId, String occurredAt,
                                             Map<String, Object> snapshot, Map<String, Object> commentary) {
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("provider", "provider-a");
        e.put("deliveryId", deliveryId);
        e.put("occurredAt", occurredAt);
        e.put("providerMatchId", "a-match-1001");
        e.put("snapshot", snapshot);
        e.put("commentary", commentary);
        return e;
    }

    private static Map<String, Object> eventSnapshotOnly(String deliveryId, String occurredAt,
                                                         Map<String, Object> snapshot) {
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("provider", "provider-a");
        e.put("deliveryId", deliveryId);
        e.put("occurredAt", occurredAt);
        e.put("providerMatchId", "a-match-1001");
        e.put("snapshot", snapshot);
        return e;
    }

    private static Map<String, Object> eventCommentaryOnly(String deliveryId, String occurredAt,
                                                           Map<String, Object> commentary) {
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("provider", "provider-a");
        e.put("deliveryId", deliveryId);
        e.put("occurredAt", occurredAt);
        e.put("providerMatchId", "a-match-1001");
        e.put("commentary", commentary);
        return e;
    }

    private static Map<String, Object> snapshot(int seq, int rev, String status, int innings, int runs, int wickets, String overs) {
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

    private static Map<String, Object> commentary(String ballId, int seq, int rev, int innings, int over, int ball, String text) {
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
