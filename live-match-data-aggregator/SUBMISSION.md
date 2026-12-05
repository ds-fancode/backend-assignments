# Submission Checklist

## Requirements vs. Implementation

| Submission Guideline | Status | Details |
|---|---|---|
| Git repository with complete solution | ✅ | Branch: `feature/live-match-aggregator` |
| Working solution with clear setup/run/verify instructions | ✅ | See `README.md` |
| Docker-based setup | ✅ | `Dockerfile` + `docker-compose.yml` |
| Automated tests for scenarios and edge cases | ✅ | 23 tests (see below) |
| README with setup, assumptions, design decisions | ✅ | `README.md` + `DESIGN.md` |

## How to Run

### Docker (Recommended)

```bash
cd live-match-data-aggregator
docker-compose up --build
```

### Without Docker

```bash
cd live-match-data-aggregator
mvn compile
mvn compile exec:java -Pprovider-b    # Terminal 1: Provider B
mvn spring-boot:run                    # Terminal 2: Aggregator
mvn compile exec:java -Pprovider-a    # Terminal 3: Provider A
```

### Run Tests

```bash
mvn test
```

## Verify It Works

```bash
# List matches
curl http://localhost:8080/matches

# Get current score
curl http://localhost:8080/matches/match-1001/score

# Get commentary
curl http://localhost:8080/matches/match-1001/commentary

# Get match detail
curl http://localhost:8080/matches/match-1001
```

## Test Coverage

| # | Required Scenario | Test File | Test Method |
|---|---|---|---|
| 1 | Ordered ingestion | `IngestionTest` | `orderedIngestion_updatesScoreAndCommentary` |
| 2 | Duplicate push delivery | `IngestionTest` | `duplicateDelivery_leavesStateUnchanged` |
| 3 | Older snapshot after newer, late ball in sequence order | `IngestionTest` | `olderSnapshotAfterNewer_keepsNewerScore_insertsLateBall` |
| 4 | Commentary correction | `IngestionTest` | `commentaryCorrection_higherRevisionReplacesText` |
| 5 | Repeated identical polls | `PollingTest` | `repeatedIdenticalScorePoll_noDuplicates`, `repeatedIdenticalCommentaryPoll_noDuplicateBalls` |
| 6 | Stale poll | `PollingTest` | `staleScorePoll_doesNotOverwriteNewerSnapshot`, `staleCommentaryRevision_doesNotOverwriteNewer` |
| 7 | Provider error leaving last good state | `PollingTest` | `providerError_scoreRemainsAvailable`, `providerError_commentaryRemainsAvailable` |
| 8 | Restart against the same database | `RestartTest` | `ingestData_thenVerifyPersists` |

### Additional Tests

| Test File | Test Method | What It Covers |
|---|---|---|
| `IngestionTest` | `commentaryCorrection_equalOrLowerRevisionIgnored` | Equal/lower revision does not replace text |
| `IngestionTest` | `sameSnapshotTuple_notApplied` | Same (sequence, revision) is not applied |
| `IngestionTest` | `higherRevisionSameSequence_applied` | Higher revision for same sequence is applied |
| `IngestionTest` | `unknownProviderMatchId_returns404` | Webhook for unknown match returns 404 |
| `IngestionTest` | `unknownClientMatchId_returns404` | Client API for unknown match returns 404 |
| `IngestionTest` | `scoreIsNull_beforeAnyData` | Score is null before ingestion |
| `IngestionTest` | `commentaryIsEmpty_beforeAnyData` | Commentary is empty before ingestion |
| `ProviderBIntegrationTest` | `initialPoll_ingestsScoreAndCommentary` | End-to-end poll ingestion |
| `ProviderBIntegrationTest` | `unchangedResponse_noDuplicates` | Unchanged poll creates no duplicates |
| `ProviderBIntegrationTest` | `newerScore_updatesStoredData` | Newer poll updates data |
| `ProviderBIntegrationTest` | `stalePoll_doesNotOverwriteNewer` | Stale poll ignored end-to-end |
| `ProviderBIntegrationTest` | `providerError_leavesLastGoodState` | 503 error preserves data end-to-end |

## Project Structure

```
live-match-data-aggregator/
├── pom.xml                          # Maven build (Spring Boot 2.7, Java 11, H2)
├── Dockerfile                       # Multi-stage Docker build
├── docker-compose.yml               # Runs all 3 components
├── README.md                        # Setup, run, and API documentation
├── DESIGN.md                        # Architecture and design decisions
├── SUBMISSION.md                    # This file
├── src/main/java/com/fancode/aggregator/
│   ├── AggregatorApplication.java   # Spring Boot entry point
│   ├── controller/
│   │   ├── WebhookController.java   # POST /webhook (Provider A push)
│   │   └── MatchController.java     # GET /matches, /score, /commentary
│   ├── service/
│   │   ├── IngestionService.java    # Core logic: snapshot/commentary ordering
│   │   └── PollerService.java       # @Scheduled polling of Provider B
│   ├── dto/                         # Data transfer objects (5 POJOs)
│   └── mock/
│       ├── ProviderARunner.java     # Sends 9 deterministic webhook events
│       └── ProviderBServer.java     # 6-step timeline mock HTTP server
├── src/main/resources/
│   ├── application.properties       # Configuration
│   ├── schema.sql                   # Database schema (auto-init)
│   └── data.sql                     # Seed data (match + provider mappings)
└── src/test/java/com/fancode/aggregator/
    ├── IngestionTest.java           # 11 tests: webhook ingestion scenarios
    ├── PollingTest.java             # 6 tests: poll ingestion scenarios
    ├── ProviderBIntegrationTest.java# 5 tests: end-to-end poll integration
    └── RestartTest.java             # 1 test: persistence across restarts
```

## Key Assumptions

- Single process, single database instance.
- Primary provider (`provider-a` by default) determines what the client API serves.
- Sequence numbers are never compared across providers.
- Automatic failover is not implemented (documented in DESIGN.md).

For full design rationale, see [DESIGN.md](./DESIGN.md).
