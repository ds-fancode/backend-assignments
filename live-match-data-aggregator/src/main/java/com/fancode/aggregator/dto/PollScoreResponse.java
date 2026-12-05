package com.fancode.aggregator.dto;

public class PollScoreResponse {

    private String provider;
    private String providerMatchId;
    private SnapshotPayload snapshot;

    public PollScoreResponse() {}

    public PollScoreResponse(String provider, String providerMatchId, SnapshotPayload snapshot) {
        this.provider = provider;
        this.providerMatchId = providerMatchId;
        this.snapshot = snapshot;
    }

    public String getProvider() { return provider; }
    public void setProvider(String provider) { this.provider = provider; }

    public String getProviderMatchId() { return providerMatchId; }
    public void setProviderMatchId(String providerMatchId) { this.providerMatchId = providerMatchId; }

    public SnapshotPayload getSnapshot() { return snapshot; }
    public void setSnapshot(SnapshotPayload snapshot) { this.snapshot = snapshot; }
}
