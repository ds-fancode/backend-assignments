package com.fancode.aggregator.controller;

import com.fancode.aggregator.dto.WebhookEvent;
import com.fancode.aggregator.service.IngestionService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class WebhookController {

    private final IngestionService ingestionService;

    public WebhookController(IngestionService ingestionService) {
        this.ingestionService = ingestionService;
    }

    @PostMapping("/webhook")
    public ResponseEntity<Map<String, Object>> receiveWebhook(@RequestBody WebhookEvent event) {
        if (event.getProvider() == null || event.getDeliveryId() == null || event.getProviderMatchId() == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "Missing required fields"));
        }
        if (event.getSnapshot() == null && event.getCommentary() == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "Event must contain snapshot or commentary"));
        }

        Map<String, Object> result = ingestionService.processWebhookEvent(event);

        if ("unknown_match".equals(result.get("reason"))) {
            return ResponseEntity.status(404).body(Map.of("error", "Unknown match"));
        }

        return ResponseEntity.ok(result);
    }
}
