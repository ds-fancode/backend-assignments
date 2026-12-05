MERGE INTO matches (id, status) KEY(id) VALUES ('match-1001', 'scheduled');

MERGE INTO provider_match_mapping (provider, provider_match_id, match_id, is_primary)
    KEY(provider, provider_match_id)
    VALUES ('provider-a', 'a-match-1001', 'match-1001', TRUE);

MERGE INTO provider_match_mapping (provider, provider_match_id, match_id, is_primary)
    KEY(provider, provider_match_id)
    VALUES ('provider-b', 'b-match-1001', 'match-1001', FALSE);
