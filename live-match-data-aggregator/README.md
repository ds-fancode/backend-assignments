# Live Sports Match Data Aggregator

A backend service that ingests live cricket match data from two providers (push and poll) and serves a unified client API.

**Tech stack:** Java 11, Spring Boot 2.7, H2 (file-based), JdbcTemplate.

## Quick Start (Docker)

```bash
cd live-match-data-aggregator
docker-compose up --build
```

This starts all three components:
- **Provider B** (mock poll provider) on port 8081
- **Aggregator** on port 8080 (polls Provider B automatically)
- **Provider A** (sends webhook events to the aggregator, then exits)

Once running, try:
```bash
curl http://localhost:8080/matches/match-1001/score
curl http://localhost:8080/matches/match-1001/commentary
```

To stop: `docker-compose down`

## Prerequisites (without Docker)

- Java 11+
- Maven 3.6+

## Running (without Docker)

Start the three components in separate terminals:

### 1. Compile

```bash
cd live-match-data-aggregator
mvn compile
```

### 2. Start Mock Provider B (poll provider)

```bash
mvn compile exec:java -Pprovider-b
# Listening on port 8081
```

### 3. Start Aggregator

```bash
mvn spring-boot:run
# Listening on port 8080
# Begins polling Provider B automatically every 5 seconds
```

### 4. Send Provider A webhooks

```bash
mvn compile exec:java -Pprovider-a
# Sends all deterministic webhook events to the aggregator and exits
```

To send Provider A webhooks to a custom URL:

```bash
mvn compile exec:java -Pprovider-a -Dexec.args="http://localhost:8080/webhook"
```

## Running Tests

```bash
mvn test
```

All 23 tests cover: ordered ingestion, duplicate delivery, out-of-order snapshots, commentary corrections, repeated polls, stale polls, provider errors, and restart durability.

## Client API

### List matches

```bash
curl http://localhost:8080/matches
```

```json
{
  "matches": [
    {
      "id": "match-1001",
      "status": "live",
      "score": { "innings": 1, "runs": 15, "wickets": 1, "overs": "0.5" }
    }
  ]
}
```

### Get match detail

```bash
curl http://localhost:8080/matches/match-1001
```

```json
{
  "id": "match-1001",
  "status": "live",
  "score": { "innings": 1, "runs": 15, "wickets": 1, "overs": "0.5" },
  "commentaryCount": 5,
  "providers": [
    { "PROVIDER": "provider-a", "PROVIDER_MATCH_ID": "a-match-1001", "IS_PRIMARY": true },
    { "PROVIDER": "provider-b", "PROVIDER_MATCH_ID": "b-match-1001", "IS_PRIMARY": false }
  ]
}
```

### Get current score

```bash
curl http://localhost:8080/matches/match-1001/score
```

```json
{
  "id": "match-1001",
  "status": "live",
  "score": { "innings": 1, "runs": 15, "wickets": 1, "overs": "0.5" }
}
```

### Get commentary

```bash
curl http://localhost:8080/matches/match-1001/commentary
```

```json
{
  "id": "match-1001",
  "commentary": [
    {
      "ballId": "pa-inn1-0.1",
      "sequence": 1,
      "revision": 1,
      "innings": 1,
      "over": 0,
      "ball": 1,
      "text": "Cracking cover drive for four!"
    }
  ]
}
```

## Webhook Endpoint

Provider A sends POST requests to `/webhook`:

```bash
curl -X POST http://localhost:8080/webhook \
  -H "Content-Type: application/json" \
  -d '{
    "provider": "provider-a",
    "deliveryId": "d-test-1",
    "occurredAt": "2026-10-22T14:00:00.000Z",
    "providerMatchId": "a-match-1001",
    "snapshot": {
      "sequence": 1, "revision": 1,
      "status": "live", "innings": 1,
      "runs": 4, "wickets": 0, "overs": "0.1"
    },
    "commentary": {
      "ballId": "inn1-0.1", "sequence": 1, "revision": 1,
      "innings": 1, "over": 0, "ball": 1,
      "text": "Four through covers."
    }
  }'
```

**Webhook response:**
- `200 {"status": "accepted"}` — event processed successfully.
- `200 {"status": "already_processed"}` — duplicate `deliveryId`, no state change.
- `400` — missing required fields.
- `404` — unknown provider match id.

If the aggregator crashes before responding, the provider should retry with the same `deliveryId`. A retry after a successful commit is safely deduplicated.

## Provider B Control

The mock Provider B exposes control endpoints for advancing its timeline:

```bash
# Advance to next state
curl -X POST http://localhost:8081/control/advance

# Jump to specific step (0-5)
curl -X POST http://localhost:8081/control/step/3

# Reset to initial state
curl -X POST http://localhost:8081/control/reset
```

Timeline steps: 0=initial, 1=unchanged, 2=newer score, 3=stale, 4=503 error, 5=recovered.

## Configuration

Environment variables (passed via `-D` flags to Spring Boot):

| Variable | Default | Description |
|---|---|---|
| `AGGREGATOR_PORT` | `8080` | Aggregator HTTP port |
| `PROVIDER_B_URL` | `http://localhost:8081` | URL the aggregator polls |
| `PRIMARY_PROVIDER` | `provider-a` | Which provider's data the client API serves |
| `POLL_INTERVAL_MS` | `5000` | How often to poll Provider B (ms) |

## Architecture

See [DESIGN.md](./DESIGN.md) for detailed design decisions covering database choice, data model, concurrency, idempotency, provider precedence, failure recovery, caching, and scaling.
