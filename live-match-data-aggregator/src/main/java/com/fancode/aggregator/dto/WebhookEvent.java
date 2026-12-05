package com.fancode.aggregator.dto;

public class WebhookEvent {

    private String provider;
    private String deliveryId;
    private String occurredAt;
    private String providerMatchId;
    private SnapshotPayload snapshot;
    private CommentaryPayload commentary;

    public WebhookEvent() {}

    public WebhookEvent(String provider, String deliveryId, String occurredAt,
                        String providerMatchId, SnapshotPayload snapshot,
                        CommentaryPayload commentary) {
        this.provider = provider;
        this.deliveryId = deliveryId;
        this.occurredAt = occurredAt;
        this.providerMatchId = providerMatchId;
        this.snapshot = snapshot;
        this.commentary = commentary;
    }

    public String getProvider() { return provider; }
    public void setProvider(String provider) { this.provider = provider; }

    public String getDeliveryId() { return deliveryId; }
    public void setDeliveryId(String deliveryId) { this.deliveryId = deliveryId; }

    public String getOccurredAt() { return occurredAt; }
    public void setOccurredAt(String occurredAt) { this.occurredAt = occurredAt; }

    public String getProviderMatchId() { return providerMatchId; }
    public void setProviderMatchId(String providerMatchId) { this.providerMatchId = providerMatchId; }

    public SnapshotPayload getSnapshot() { return snapshot; }
    public void setSnapshot(SnapshotPayload snapshot) { this.snapshot = snapshot; }

    public CommentaryPayload getCommentary() { return commentary; }
    public void setCommentary(CommentaryPayload commentary) { this.commentary = commentary; }
}
