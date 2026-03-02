# Endpoint Security Data Pipeline

A simulated endpoint security data pipeline with MITRE ATT&CK-informed alert generation and a secure REST API for querying and analyzing collected security event data.

## Getting Started

### Prerequisites

**Docker (recommended):** Docker and Docker Compose.

**Local development:** Java 25 (Eclipse Temurin recommended), PostgreSQL 16, MongoDB 7, Redis 7.

### Option A — Docker Compose (single container)

```bash
docker-compose up --build
```

This starts the app with all infrastructure (PostgreSQL, MongoDB, Redis). The app runs both API and ingestion in a single container on `localhost:8080`.

### Option B — Docker Compose (split API/ingest)

```bash
docker-compose --profile split up --build
```

Runs API and ingestion as separate containers. API listens on port 8080; ingestion runs headless on port 8081.

### Option C — Local (no Docker)

Requires PostgreSQL, MongoDB, and Redis running locally on default ports.

```bash
./dev.sh build   # clean build + tests
./dev.sh run     # build bootJar + start app locally
```

See `./dev.sh help` for all available commands (test, lint, format, smoke, docker, etc.).

### What Starts

- **App** — Spring Boot on `localhost:8080` (API + event generation + ingestion)
- **PostgreSQL** — stores normalized non-alert security events (port 5432)
- **MongoDB** — stores alert events with MITRE ATT&CK metadata (port 27017)
- **Redis** — backs per-IP rate limiting (port 6379)
- **Prometheus** — scrapes app metrics (port 9090)
- **Grafana** — pre-provisioned pipeline dashboard (port 3000, login `admin`/`admin`)

The app begins generating simulated endpoint events immediately on startup. Events flow through the processing pipeline, get written to `data/events.jsonl`, and are ingested into the appropriate database in real time.

### Quick Smoke Test

```bash
# 1. Get an admin JWT token
TOKEN=$(curl -s -X POST http://localhost:8080/api/v1/auth/token \
  -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"admin123"}' | jq -r '.token')

# 2. Fleet-wide summary (all endpoints)
curl -s http://localhost:8080/api/v1/summary \
  -H "Authorization: Bearer $TOKEN" | jq

# 3. High-severity alerts (score >= 70)
curl -s "http://localhost:8080/api/v1/alerts?min_score=70" \
  -H "Authorization: Bearer $TOKEN" | jq

# 4. Verify analyst cannot access alerts (expect 403)
ANALYST_TOKEN=$(curl -s -X POST http://localhost:8080/api/v1/auth/token \
  -H 'Content-Type: application/json' \
  -d '{"username":"analyst","password":"analyst123"}' | jq -r '.token')

curl -s http://localhost:8080/api/v1/alerts \
  -H "Authorization: Bearer $ANALYST_TOKEN" | jq
# → {"status":403,"error":"Forbidden","message":"Access denied: insufficient permissions",...}
```

Wait ~10-15 seconds after startup for enough events to accumulate before querying.

---

## Architecture

```
┌──────────────────┐    ┌────────────┐    ┌─────────────┐
│  Event Generator │───▶│  Pipeline  │───▶│  JSONL File │
│  (@Scheduled)    │    │  Processor │    │  (flat file) │
│  5 Endpoints     │    │  4 stages  │    └─────────────┘
│  Attack Chains   │    └─────┬──────┘
└──────────────────┘          │
                              │  EventRouter (synchronous dual-write)
                              │
                    ┌─────────┴─────────┐
                    │                   │
           ┌───────▼────────┐  ┌───────▼────────┐
           │  PostgreSQL    │  │  MongoDB       │
           │  (non-alerts)  │  │  (alerts only) │
           └────────────────┘  └────────────────┘
```

### Direct Dual-Write Ingestion

Event producers write synchronously to the appropriate database:

1. **JSONL file output** — Every processed event is appended to `data/events.jsonl` as a flat-file record. This satisfies the spec requirement for "temporarily stored in a simple, flat-file structure."

2. **EventRouter** — After pipeline processing, events are routed synchronously: non-alert events go to PostgreSQL via batch INSERT with ON CONFLICT deduplication; alert events go to MongoDB with 3-retry exponential backoff. Failed alert writes are dead-lettered to `data/dead-letter.jsonl` with an ERROR log.

3. **Natural backpressure** — Synchronous writes mean the generator blocks on DB latency, preventing unbounded queue buildup or silent drops.

On startup, `FileIngestionRunner` replays any events from the JSONL file through the same EventRouter path.

### Data Flow

1. `EventGenerator` runs on a 2-second schedule, driving 5 `EndpointSimulator` instances
2. Each simulator produces events — mostly normal, but periodically triggers an **attack chain** (correlated multi-stage attacks following MITRE ATT&CK patterns)
3. Events pass through the **processing pipeline** (Chain of Responsibility):
   - `TimestampNormalizationStage` — ensures millisecond-precision ISO 8601
   - `DenylistFilterStage` — drops `system_idle_process`, `svchost.exe`
   - `AlertClassificationStage` — sets `is_alert` based on `alert_score` presence
   - `AnomalyDetectionStage` — tracks frequency patterns via Welford's online algorithm
4. Processed events are written to JSONL and routed to PostgreSQL (non-alerts) or MongoDB (alerts)

---

## API Reference

### Authentication

| Endpoint | Method | Auth | Description |
|----------|--------|------|-------------|
| `/api/v1/auth/token` | POST | None | Get JWT token |

```bash
curl -X POST http://localhost:8080/api/v1/auth/token \
  -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"admin123"}'
```

Response:
```json
{
  "token": "eyJhbGciOiJIUzI1...",
  "type": "Bearer",
  "role": "ADMIN",
  "expiresIn": 3600
}
```

### Event Summary

| Endpoint | Method | Auth | Roles |
|----------|--------|------|-------|
| `/api/v1/summary` | GET | Bearer JWT | ADMIN, ANALYST |
| `/api/v1/summary/{endpointId}` | GET | Bearer JWT | ADMIN, ANALYST |

```bash
# Fleet-wide summary
curl http://localhost:8080/api/v1/summary \
  -H "Authorization: Bearer $TOKEN"

# Single endpoint
curl http://localhost:8080/api/v1/summary/<endpoint_id> \
  -H "Authorization: Bearer $TOKEN"
```

Fleet summary response:
```json
{
  "totalEndpoints": 5,
  "totalEvents": 4230,
  "totalAlerts": 47,
  "topAlertingEndpoints": [
    {"endpointId": "...", "alertCount": 12, "highestScore": 92}
  ],
  "eventTypeDistribution": [
    {"eventType": "process_start", "count": 1450},
    {"eventType": "file_access", "count": 1380},
    {"eventType": "network_connection", "count": 1400}
  ]
}
```

### Alerts

| Endpoint | Method | Auth | Roles |
|----------|--------|------|-------|
| `/api/v1/alerts` | GET | Bearer JWT | ADMIN only |

Query parameters:
- `endpoint_id` (optional) — filter by endpoint
- `min_score` (optional, 1-100) — minimum alert score threshold
- `limit` (optional, 1-100, default 20) — maximum number of alerts to return
- `page` (optional, default 0) — zero-indexed page number for pagination

```bash
# All recent alerts
curl http://localhost:8080/api/v1/alerts \
  -H "Authorization: Bearer $TOKEN"

# Filtered: high-severity alerts for a specific endpoint
curl "http://localhost:8080/api/v1/alerts?endpoint_id=<id>&min_score=70" \
  -H "Authorization: Bearer $TOKEN"
```

Alert response includes `scoreBreakdown` showing why the alert scored as it did:
```json
{
  "alerts": [{
    "eventId": "...",
    "alertScore": 85,
    "alertReason": "T1059.001 - Suspicious PowerShell execution with encoded command bypass",
    "mitreTechniqueId": "T1059.001",
    "mitreTactic": "Execution",
    "scoreBreakdown": {
      "processRarity": 25,
      "timeOfDay": 15,
      "tacticSeverity": 20,
      "anomalyScore": 15,
      "parentProcess": 10
    }
  }],
  "count": 1,
  "limit": 20,
  "page": 0
}
```

### Additional Endpoints

| Endpoint | Description |
|----------|-------------|
| `/swagger-ui.html` | Interactive API documentation |
| `/actuator/health` | Health check |

### Observability

Docker Compose includes Prometheus and Grafana with a pre-provisioned dashboard.

- **Grafana** — `http://localhost:3000` (login `admin`/`admin`). The `Endpoint Security Pipeline` dashboard shows event throughput, DB write latency, buffer depth, and rate-limit rejections.
- **Prometheus** — `http://localhost:9090`. Scrapes the app's `/actuator/prometheus` endpoint.

Key metrics exported: `pipeline_events_generated_total`, `ingestion_db_write_duration`, `pipeline_e2e_latency`, `api_rate_limit_rejected`, `ingest_buffer_depth`.

---

## Security Model

### JWT Authentication Flow

```
Client                          Server
  │                                │
  │  POST /api/v1/auth/token       │
  │  {username, password}          │
  │───────────────────────────────▶│
  │                                │  Validate credentials
  │  {token, type, role, expiry}   │  Generate HMAC-SHA256 JWT
  │◀───────────────────────────────│
  │                                │
  │  GET /api/v1/alerts            │
  │  Authorization: Bearer <jwt>   │
  │───────────────────────────────▶│
  │                                │  Validate JWT signature
  │  200 OK / 401 / 403            │  Extract role → check RBAC
  │◀───────────────────────────────│
```

### Role Matrix

| Endpoint | ADMIN | ANALYST | Unauthenticated |
|----------|-------|---------|-----------------|
| `POST /api/v1/auth/token` | - | - | Allowed |
| `GET /api/v1/summary/**` | Allowed | Allowed | 401 |
| `GET /api/v1/alerts` | Allowed | **403** | 401 |

### Hardcoded Test Users

| Username | Password | Role |
|----------|----------|------|
| `admin` | `admin123` | ADMIN |
| `analyst` | `analyst123` | ANALYST |

### Security Filters (execution order)

`Request → RateLimitingFilter (60 req/min per IP) → JwtAuthenticationFilter → AuditLoggingFilter → Controller`

### Security Trade-offs and Production Considerations

| Concern | Current Implementation | Production Approach |
|---------|----------------------|---------------------|
| **JWT secret** | Hardcoded in `application.yml` | Inject via `JWT_SECRET` env var; rotate periodically |
| **Actuator endpoints** | `/health` and `/info` public; metrics/prometheus require auth | Network-level restriction or service account tokens for Prometheus scraping |
| **Hardcoded credentials** | `admin`/`analyst` in memory | External identity provider (LDAP/OIDC); bcrypt-hashed credentials in database |
| **Rate limiting** | Per-IP via Redis (60 req/min); uses `X-Forwarded-For` leftmost IP behind proxies | API gateway-level throttling; trusted proxy allowlist for `X-Forwarded-For` validation |

---

## Design Decisions

### Why MITRE ATT&CK technique IDs for alert reasons?
Real EDR products map detections to ATT&CK. Using actual technique IDs (T1059.001, T1003.001, etc.) makes the simulated data look realistic and demonstrates domain familiarity. The `MitreAttackTechnique` enum maps technique → tactic → processes → alert reason template.

### Why weighted alert scoring instead of random integers?
A random `alert_score` between 1-100 has no analytical value. The `AlertScoreCalculator` derives scores from five weighted factors (process rarity, time of day, MITRE tactic severity, anomaly z-score, parent process suspicion). This means high-scoring alerts are *explainably* high-scoring — the `scoreBreakdown` in the API response shows exactly why.

### Why attack chains instead of random alert events?
Real attacks are correlated sequences (recon → execution → credential access → exfiltration). The `EndpointSimulator` state machine periodically triggers multi-stage attack chains so the alert data tells a story, not random noise. Each chain's events share an `attackChainId` for correlation.

### Why PostgreSQL + MongoDB (not just one)?
The spec requires two distinct stores. Non-alert events are relational and benefit from SQL aggregation queries (GROUP BY endpoint_id, event_type). Alert events have variable schema (scoreBreakdown, MITRE metadata) and benefit from MongoDB's flexible document model with compound indexes following MongoDB's ESR (Equality, Sort, Range) rule.

### Why synchronous writes instead of async queues?
For an assessment MVP, direct dual-write is simpler and more reliable than async message queues. Synchronous writes provide natural backpressure (the generator slows if the DB is slow), guarantee no silent data drops, and make the data flow easy to reason about. Failed Mongo writes retry 3 times with exponential backoff before dead-lettering, giving at-least-once semantics without infrastructure complexity.

---

## Delivery Semantics

The pipeline guarantees **at-least-once delivery** with UUID-based deduplication at the database layer.

### Failure Scenarios

| Failure | Behavior | Data Impact |
|---------|----------|-------------|
| **App crash** | JSONL file preserves all processed events; `FileIngestionRunner` replays on restart | No data loss |
| **PG crash** | Batch insert fails → exception propagated → generator blocks | No silent drops; events retry on next batch |
| **Mongo crash** | 3 retries with exponential backoff → dead-letter JSONL + ERROR log | Alert events preserved in dead-letter file |
| **DB error during file replay** | Failed chunk is dead-lettered; remaining chunks continue processing; file is NOT cleared | No data loss — file replayed on next restart |
| **Duplicate event** | `ON CONFLICT (event_id) DO NOTHING` (PG) / `DuplicateKeyException` handled (Mongo) | Idempotent; no duplicates |

### Dead Letter File

Events that fail routing during ingestion (real-time Mongo failures after 3 retries, or batch routing failures during file replay) are appended to `data/dead-letter.jsonl` with a counter metric (`pipeline.dead.letter.written`). Dead-lettered events can be replayed via `FileIngestionRunner`.

Replaying already-ingested events is safe: `ON CONFLICT DO NOTHING` (PG) and `DuplicateKeyException` handling (Mongo) ensure idempotent re-processing.

---

## Load Scenario

### Steady State
```bash
# Default config: 5 endpoints × 10 events/batch × 1 batch/2s = 25 events/sec
docker-compose up --build
```

### Burst
```bash
# Increase generator throughput
APP_GENERATOR_EVENTS_PER_BATCH=100 APP_GENERATOR_BATCH_INTERVAL_MS=500 docker-compose up --build
# → 1000 events/sec burst
```

---

## What I'd Do With More Time

- **Cursor-based pagination** on the alerts endpoint (currently uses skip/limit which is fine at demo scale; would add `after` cursor for deep paging over large datasets)
- **Alerting rules engine** — configurable thresholds that trigger webhook notifications
- **Attack chain visualization** — timeline view showing how chain stages correlate
- **Integration tests with Testcontainers** — real PG + Mongo in CI

---

## Deployment

### Build and Push

```bash
docker build -t endpoint-security-pipeline .
docker tag endpoint-security-pipeline <registry>/endpoint-security-pipeline:latest
docker push <registry>/endpoint-security-pipeline:latest
```

### Required Environment Variables

| Variable | Description | Default |
|----------|-------------|---------|
| `SPRING_PROFILES_ACTIVE` | Active profiles (`docker,api,ingest` for combined; `docker,api` or `docker,ingest` for split) | `default` |
| `DB_USERNAME` / `DB_PASSWORD` | PostgreSQL credentials | `postgres` / `postgres` |
| `JWT_SECRET` | HMAC-SHA256 signing key (min 256 bits) | hardcoded dev key |
| `ADMIN_PASSWORD` / `ANALYST_PASSWORD` | Demo user passwords | `admin123` / `analyst123` |
| `REDIS_HOST` / `REDIS_PORT` | Redis connection | `localhost` / `6379` |

### Profile Selection

| Mode | Profiles | Use Case |
|------|----------|----------|
| Combined | `docker,ingest,api` | Single container running everything |
| API only | `docker,api` | Serves REST API, no event generation |
| Ingest only | `docker,ingest` | Generates and ingests events, no HTTP API |
| Local dev | (none — uses `default`) | All beans active, localhost DB connections |

---

## Reviewer Quick-Start

Key files for navigating the codebase:

| Area | Files |
|------|-------|
| **REST API** | `api/controller/AlertController.java`, `api/controller/SummaryController.java`, `api/controller/AuthController.java` |
| **Business logic** | `service/AlertService.java`, `service/SummaryService.java` |
| **Pipeline** | `pipeline/stage/*.java` (4 processing stages), `pipeline/output/JsonlFileWriter.java` |
| **Ingestion** | `ingestion/EventRouter.java` (dual-write), `ingestion/FileIngestionRunner.java` (replay) |
| **Generation** | `generator/EventGenerator.java`, `generator/EndpointSimulator.java`, `generator/AttackChainGenerator.java` |
| **Security** | `security/SecurityConfig.java`, `security/JwtAuthenticationFilter.java`, `security/RateLimitingFilter.java` |
| **Persistence** | `persistence/postgres/` (JPA), `persistence/mongo/` (MongoDB documents + projections) |
| **Config** | `config/CacheConfig.java`, `config/PipelineConfig.java`, `application.yml` |

---

## Assumptions and Limitations

- **Demo credentials**: `admin`/`analyst` users are hardcoded in-memory. Passwords are configurable via env vars but there is no user management API.
- **JWT secret**: A default secret is hardcoded in `application.yml` for local dev. Production deployments must inject `JWT_SECRET`.
- **No message queue**: The pipeline uses synchronous dual-write instead of Kafka/RabbitMQ. This simplifies the architecture but couples the generator to DB write latency.
- **File replay semantics**: `FileIngestionRunner` replays the entire JSONL file on every startup. Deduplication at the DB layer (`ON CONFLICT DO NOTHING` / `DuplicateKeyException`) makes this idempotent but not zero-cost.
- **Summary caching**: Caffeine caches (30s TTL) with event-driven invalidation on ingestion. Summaries may be briefly stale during the TTL window if invalidation events are missed.
- **Rate limiting**: Per-IP via Redis sliding window (60 req/min). No distributed coordination across multiple API instances.
- **Single-node only**: No clustering, leader election, or distributed locking. The split `api`/`ingest` profile mode supports horizontal read scaling but not write scaling.

---

## Project Structure

```
src/main/java/com/endpointsecurity/pipeline/
├── EndpointSecurityApplication.java     Entry point
├── domain/model/                        Core domain (SecurityEvent, EventType, MitreAttackTechnique)
├── generator/                           Event generation (EndpointSimulator, AttackChainGenerator)
├── pipeline/                            Processing pipeline (4 stages, JSONL output, anomaly detection)
├── ingestion/                           EventRouter (dual-write), file replay, dead-letter writer
├── persistence/                         Data access (PostgreSQL JPA, MongoDB documents)
├── api/                                 REST controllers, DTOs, exception handling
├── service/                             Business logic (SummaryService, AlertService)
├── security/                            JWT auth, RBAC, rate limiting, audit logging
└── config/                              Spring configuration (caching, pipeline, scheduling)
```

---

*Built with Java 25, Spring Boot 4.0, Spring Security 7, Jackson 3, PostgreSQL, MongoDB, Redis, and Docker Compose.*
