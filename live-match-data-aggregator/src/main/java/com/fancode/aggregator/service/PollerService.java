package com.fancode.aggregator.service;

import com.fancode.aggregator.dto.PollCommentaryResponse;
import com.fancode.aggregator.dto.PollScoreResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

@Service
public class PollerService {

    private static final Logger log = LoggerFactory.getLogger(PollerService.class);

    private final JdbcTemplate jdbc;
    private final IngestionService ingestionService;
    private final String providerBUrl;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;

    public PollerService(JdbcTemplate jdbc,
                         IngestionService ingestionService,
                         @Value("${app.provider-b-url}") String providerBUrl,
                         ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.ingestionService = ingestionService;
        this.providerBUrl = providerBUrl;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        this.objectMapper = objectMapper;
    }

    @Scheduled(fixedDelayString = "${app.poll-interval-ms:5000}")
    public void poll() {
        List<Map<String, Object>> mappings = jdbc.queryForList(
                "SELECT provider_match_id, match_id FROM provider_match_mapping WHERE provider = 'provider-b'");

        for (Map<String, Object> mapping : mappings) {
            String providerMatchId = (String) mapping.get("provider_match_id");
            pollMatch(providerMatchId);
        }
    }

    private void pollMatch(String providerMatchId) {
        pollScore(providerMatchId);
        pollCommentary(providerMatchId);
    }

    private void pollScore(String providerMatchId) {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(providerBUrl + "/provider/matches/" + providerMatchId + "/score"))
                    .timeout(Duration.ofSeconds(5))
                    .GET()
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() == 200) {
                PollScoreResponse scoreResponse = objectMapper.readValue(response.body(), PollScoreResponse.class);
                ingestionService.processPollScore(scoreResponse);
            } else {
                log.warn("[poller] score poll returned {} for {}", response.statusCode(), providerMatchId);
            }
        } catch (Exception e) {
            log.error("[poller] score poll failed for {}: {}", providerMatchId, e.getMessage());
        }
    }

    private void pollCommentary(String providerMatchId) {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(providerBUrl + "/provider/matches/" + providerMatchId + "/commentary"))
                    .timeout(Duration.ofSeconds(5))
                    .GET()
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() == 200) {
                PollCommentaryResponse commentaryResponse = objectMapper.readValue(response.body(), PollCommentaryResponse.class);
                ingestionService.processPollCommentary(commentaryResponse);
            } else {
                log.warn("[poller] commentary poll returned {} for {}", response.statusCode(), providerMatchId);
            }
        } catch (Exception e) {
            log.error("[poller] commentary poll failed for {}: {}", providerMatchId, e.getMessage());
        }
    }
}
