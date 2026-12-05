package com.fancode.aggregator.dto;

import java.util.List;

public class PollCommentaryResponse {

    private String provider;
    private String providerMatchId;
    private List<CommentaryPayload> items;

    public PollCommentaryResponse() {}

    public PollCommentaryResponse(String provider, String providerMatchId,
                                  List<CommentaryPayload> items) {
        this.provider = provider;
        this.providerMatchId = providerMatchId;
        this.items = items;
    }

    public String getProvider() { return provider; }
    public void setProvider(String provider) { this.provider = provider; }

    public String getProviderMatchId() { return providerMatchId; }
    public void setProviderMatchId(String providerMatchId) { this.providerMatchId = providerMatchId; }

    public List<CommentaryPayload> getItems() { return items; }
    public void setItems(List<CommentaryPayload> items) { this.items = items; }
}
