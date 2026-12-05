package com.fancode.aggregator.mock;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

public class ProviderBServer {

    private final HttpServer server;
    private final AtomicInteger step = new AtomicInteger(0);
    private final ObjectMapper mapper = new ObjectMapper();

    public ProviderBServer(int port) throws IOException {
        server = HttpServer.create(new InetSocketAddress(port), 0);

        server.createContext("/provider/matches/", exchange -> {
            String path = exchange.getRequestURI().getPath();

            if (!path.contains("b-match-1001")) {
                sendJson(exchange, 404, Map.of("error", "Match not found"));
                return;
            }

            if (path.endsWith("/score") && "GET".equals(exchange.getRequestMethod())) {
                handleScore(exchange);
            } else if (path.endsWith("/commentary") && "GET".equals(exchange.getRequestMethod())) {
                handleCommentary(exchange);
            } else {
                sendJson(exchange, 404, Map.of("error", "Not found"));
            }
        });

        server.createContext("/control/advance", exchange -> {
            if ("POST".equals(exchange.getRequestMethod())) {
                int s = step.incrementAndGet();
                sendJson(exchange, 200, Map.of("step", s));
            }
        });

        server.createContext("/control/reset", exchange -> {
            if ("POST".equals(exchange.getRequestMethod())) {
                step.set(0);
                sendJson(exchange, 200, Map.of("step", 0));
            }
        });

        server.createContext("/control/step/", exchange -> {
            if ("POST".equals(exchange.getRequestMethod())) {
                String p = exchange.getRequestURI().getPath();
                int n = Integer.parseInt(p.substring(p.lastIndexOf('/') + 1));
                step.set(n);
                sendJson(exchange, 200, Map.of("step", n));
            }
        });
    }

    public void start() {
        server.start();
        System.out.println("[provider-b] listening on port " + server.getAddress().getPort());
    }

    public void stop() {
        server.stop(0);
    }

    public int getPort() {
        return server.getAddress().getPort();
    }

    public void setStep(int s) {
        step.set(s);
    }

    public void reset() {
        step.set(0);
    }

    // ---- Timeline states ----

    private static final List<Object> TIMELINE = List.of(
            // Step 0: initial data
            "state0",
            // Step 1: unchanged (same as step 0)
            "unchanged",
            // Step 2: newer score + new commentary
            "state2",
            // Step 3: stale response
            "state3",
            // Step 4: 503 error
            "error",
            // Step 5: recovered, newer data
            "state5"
    );

    private Map<String, Object> getScoreState() {
        int idx = Math.min(step.get(), TIMELINE.size() - 1);
        String state = (String) TIMELINE.get(idx);

        if ("unchanged".equals(state)) state = "state0";
        if ("error".equals(state)) return null;

        if ("state0".equals(state) || "state3".equals(state)) {
            return makeSnapshot(1, 1, "live", 1, 5, 0, "0.5");
        } else if ("state2".equals(state)) {
            return makeSnapshot(2, 1, "live", 1, 12, 0, "1.2");
        } else if ("state5".equals(state)) {
            return makeSnapshot(3, 1, "live", 1, 20, 1, "2.3");
        } else {
            return null;
        }
    }

    private List<Map<String, Object>> getCommentaryState() {
        int idx = Math.min(step.get(), TIMELINE.size() - 1);
        String state = (String) TIMELINE.get(idx);

        if ("unchanged".equals(state)) state = "state0";
        if ("error".equals(state)) return null;

        List<Map<String, Object>> base = new ArrayList<>(Arrays.asList(
                makeBall("pb-inn1-0.1", 1, 1, 1, 0, 1, "Bowled short, defended."),
                makeBall("pb-inn1-0.2", 2, 1, 1, 0, 2, "Driven through covers for two."),
                makeBall("pb-inn1-0.3", 3, 1, 1, 0, 3, "Edged, just short of slip."),
                makeBall("pb-inn1-0.4", 4, 1, 1, 0, 4, "Wide outside off."),
                makeBall("pb-inn1-0.5", 5, 1, 1, 0, 5, "Flicked off the pads for one.")
        ));

        if ("state0".equals(state) || "state3".equals(state)) {
            return base;
        } else if ("state2".equals(state)) {
            base.add(makeBall("pb-inn1-1.1", 6, 1, 1, 1, 1, "Full toss, driven for four."));
            base.add(makeBall("pb-inn1-1.2", 7, 1, 1, 1, 2, "Cut hard for three."));
            return base;
        } else if ("state5".equals(state)) {
            base.add(makeBall("pb-inn1-1.1", 6, 1, 1, 1, 1, "Full toss, driven for four."));
            base.add(makeBall("pb-inn1-1.2", 7, 1, 1, 1, 2, "Cut hard for three."));
            base.add(makeBall("pb-inn1-2.1", 8, 1, 1, 2, 1, "Nipped back in, bowled!"));
            base.add(makeBall("pb-inn1-2.2", 9, 1, 1, 2, 2, "New batter, defended carefully."));
            base.add(makeBall("pb-inn1-2.3", 10, 1, 1, 2, 3, "Pushed to mid-on for a single."));
            return base;
        } else {
            return base;
        }
    }

    private void handleScore(HttpExchange exchange) throws IOException {
        Map<String, Object> snapshot = getScoreState();
        if (snapshot == null) {
            sendJson(exchange, 503, Map.of("error", "Service temporarily unavailable"));
            return;
        }

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("provider", "provider-b");
        response.put("providerMatchId", "b-match-1001");
        snapshot.put("asOf", Instant.now().toString());
        response.put("snapshot", snapshot);
        sendJson(exchange, 200, response);
    }

    private void handleCommentary(HttpExchange exchange) throws IOException {
        List<Map<String, Object>> items = getCommentaryState();
        if (items == null) {
            sendJson(exchange, 503, Map.of("error", "Service temporarily unavailable"));
            return;
        }

        String now = Instant.now().toString();
        items.forEach(item -> item.put("occurredAt", now));

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("provider", "provider-b");
        response.put("providerMatchId", "b-match-1001");
        response.put("items", items);
        sendJson(exchange, 200, response);
    }

    private static Map<String, Object> makeSnapshot(int seq, int rev, String status, int innings, int runs, int wickets, String overs) {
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

    private static Map<String, Object> makeBall(String ballId, int seq, int rev, int innings, int over, int ball, String text) {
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

    private void sendJson(HttpExchange exchange, int status, Object body) throws IOException {
        byte[] bytes = mapper.writeValueAsBytes(body);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    public static void main(String[] args) throws IOException {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 8081;
        ProviderBServer server = new ProviderBServer(port);
        server.start();
        System.out.println("[provider-b] endpoints:");
        System.out.println("  GET /provider/matches/:id/score");
        System.out.println("  GET /provider/matches/:id/commentary");
        System.out.println("  POST /control/advance");
        System.out.println("  POST /control/reset");
        System.out.println("  POST /control/step/:n");
    }
}
