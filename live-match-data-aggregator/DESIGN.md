# Design Document — Live Sports Match Data Aggregator

## Database Choice

**H2** in file mode via Spring Boot JDBC.

- Zero external dependencies a reviewer can run the project without installing a database server.
- File-based persistence (`jdbc:h2:file:./data/matchdb`) survives process restarts automatically.
- The H2 engine runs in-process, so there is no network overhead for queries.
- For tests, H2 runs in-memory for speed and isolation.

Trade-off: H2 is not a production database. Its single-writer semantics and in-process model match the assignment's scope (one process, one match). For production, PostgreSQL would replace it.

## Data Model

```
matches (id PK, status)
provider_match_mapping (provider + provider_match_id PK → match_id, is_primary)
provider_snapshots (match_id + provider PK → sequence, revision, status, innings, runs, wickets, overs, occurred_at)
provider_commentary (match_id + provider + ball_id PK → sequence, revision, innings, over_num, ball, text, occurred_at)
delivery_log (provider + delivery_id PK)
```

Key design decisions:

- **One snapshot row per (match, provider).** Only the latest accepted snapshot is stored. An incoming snapshot replaces the stored row only when its `(sequence, revision)` tuple is strictly greater.
- **One commentary row per (match, provider, ball_id).** The `revision` column tracks corrections. A higher revision overwrites the row; equal or lower is ignored.
- **Provider-scoped data.** Snapshots and commentary are stored per-provider. The client API reads from the configured primary provider only. Sequence numbers are never compared across providers.

## Concurrency

The system runs as a single Spring Boot process. Concurrency comes from:

1. **Webhook ingestion** — Tomcat handles concurrent POST requests on its thread pool.
2. **Poller** — a `@Scheduled` method on a separate thread fetches from Provider B.

Both paths write to the same H2 database via `JdbcTemplate`. The `processWebhookEvent` method is `@Transactional`, which wraps the delivery-log check, snapshot application, and commentary application in a single database transaction.

For delivery deduplication, the method attempts to INSERT into `delivery_log` first. If the insert throws `DuplicateKeyException`, the delivery was already processed. This is atomic at the database level and handles concurrent duplicate deliveries correctly.

Assumption: a single process. If multiple instances were needed, we would move to PostgreSQL with row-level locking or advisory locks.

## Idempotency

### Push path (Provider A)

Each webhook event carries a `deliveryId`. Before processing, we try to INSERT into `delivery_log`. If the insert throws a `DuplicateKeyException`, we return `{"status": "already_processed"}` with no state changes. This is atomic — the INSERT either succeeds or fails based on the primary key constraint.

**Webhook response contract:** A `200` response means the event has been durably processed. If the aggregator crashes *before* responding, the provider should retry with the same `deliveryId`. The retry will either be processed normally (if the transaction did not commit) or be recognized as a duplicate (if it did).

### Poll path (Provider B)

There are no delivery IDs for poll responses. Idempotency comes from the snapshot and commentary ordering rules:

- A snapshot with the same or older `(sequence, revision)` is silently dropped.
- A commentary item with the same `ball_id` and equal or lower `revision` is silently dropped.

Polling an unchanged Provider B response has no effect on stored state.

## Push Path vs. Poll Path

| Aspect | Push (Provider A) | Poll (Provider B) |
|---|---|---|
| Trigger | Provider POSTs to `/webhook` | Aggregator fetches on a `@Scheduled` timer |
| Idempotency | `deliveryId` in `delivery_log` | Snapshot/commentary ordering rules |
| Atomicity | Single `@Transactional` per event | Separate score + commentary fetches |
| Latency | Near real-time (provider decides when) | Bounded by poll interval (default 5s) |
| Error handling | Return 500 → provider retries | Catch exception → skip, keep last good state |

Both paths share the same `applySnapshot` and `applyCommentary` methods in `IngestionService`, ensuring identical ordering and deduplication logic.

## Provider Precedence and Conflict Handling

**Rule: configured primary provider wins.** Default is `provider-a` (configurable via `PRIMARY_PROVIDER` env var or `app.primary-provider` property).

The client API (`/matches/:id/score`, `/matches/:id/commentary`) reads exclusively from the primary provider's stored data. The secondary provider's data is persisted but not served unless the primary is changed.

This avoids the complexity of merging two independent sequence spaces. If the primary provider has no data yet, the score returns `null` rather than falling back — this avoids mixing data from two providers with potentially different views of the match.

**Automatic failover** is not implemented. During a primary-provider outage, the last good score and commentary from that provider remain available through the read API. A failover mechanism could be added by checking the secondary provider's snapshot when the primary's `occurred_at` is stale.

## Failure Recovery

### Aggregator crash

- **Database:** H2 file mode uses an append-only transaction log. Committed transactions survive a crash. Uncommitted transactions are rolled back on the next startup.
- **Webhook events:** If the aggregator crashes before sending the HTTP response, the provider retries. The `deliveryId` check handles the case where the transaction committed but the response was lost.
- **Poller:** On restart, Spring Boot reinitializes `@Scheduled` polling. Any data already stored persists in the H2 file. The next poll applies the standard ordering rules.

### Provider errors

- **Provider A down:** No webhooks arrive. Stored state is unchanged. The client API continues serving the last known score and commentary.
- **Provider B returns 503:** The poller catches the exception, logs it, and does nothing. The next poll interval tries again. Stored state from the last successful poll remains available.

## Caching

No explicit caching layer is implemented. H2 maintains an in-memory page cache that serves reads efficiently for the working set. For a single-match, low-traffic scenario this is sufficient.

For production, an in-memory cache (e.g., Caffeine or Redis) in front of the client API would reduce database load. The cache would be invalidated on each successful snapshot or commentary write. TTL-based expiry (e.g., 1 second) would be a simple alternative.

## First Bottleneck

**Write contention on H2's single-writer lock.** If Provider A sends bursts of webhooks while the poller is also writing, all writes serialize through one lock. At the scale of one match this is irrelevant, but it would become the bottleneck as matches or providers scale.

## Scaling to Hundreds of Concurrent Matches

1. **Replace H2 with PostgreSQL.** Row-level locking allows concurrent writes to different matches. Use `INSERT ... ON CONFLICT` for atomic upserts.
2. **Partition by match.** Each match's ingestion can run independently. A message queue (e.g., Kafka or RabbitMQ) could fan out provider events to per-match workers.
3. **Read replicas or caching.** For heavy read traffic, add an in-memory cache (Redis, Caffeine) with short TTL, invalidated on writes.
4. **Horizontal scaling.** Multiple aggregator instances, each handling a subset of matches. Provider A webhooks routed by match ID. Provider B polling distributed across instances.
5. **Connection pooling.** PostgreSQL connection pooling (HikariCP, PgBouncer) to handle many concurrent requests without exhausting database connections.
