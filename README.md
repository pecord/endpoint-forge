# Endpoint Security Data Pipeline

A simulated endpoint security data pipeline with MITRE ATT&CK-informed alert generation and a secure REST API for querying and analyzing collected security event data.

## Getting Started

### Prerequisites
- Docker and Docker Compose

### Run the Full Stack

```bash
docker-compose up --build
```

This starts three services:
- **App** — Spring Boot on `localhost:8080`
- **PostgreSQL** — stores non-alert security events (port 5432)
- **MongoDB** — stores alert events with MITRE ATT&CK metadata (port 27017)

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
┌──────────────────┐    ┌────────────┐    ┌──────────────────┐    ┌────────────────┐
│  Event Generator │───▶│  Pipeline  │───▶│  Spring Boot App │───▶│  PostgreSQL    │
│  (@Scheduled)    │    │  Processor │    │  REST API + Auth │    │  (non-alerts)  │
│                  │    │  + JSONL   │    │  SSE Streaming   │    └────────────────┘
│  5 Endpoints     │    │  Output    │    │  Rate Limiting   │
│  Attack Chains   │    └────────────┘    └──────────────────┘───▶│  MongoDB       │
└──────────────────┘                      │  Dashboard (HTML)│    │  (alerts only) │
                                          └──────────────────┘    └────────────────┘
```

### Dual Ingestion Path (by design)

The system uses **two parallel ingestion paths**, and both are intentional:

1. **JSONL file output** — Every processed event is appended to `data/events.jsonl` as a flat-file record. This satisfies the spec requirement for "temporarily stored in a simple, flat-file structure" and provides an audit trail / replay capability.

2. **Real-time database ingestion** — Simultaneously, events are routed to the appropriate database (PostgreSQL for non-alerts, MongoDB for alerts). This powers the live API without requiring a separate batch import step.

This means the JSONL file and the databases stay in sync. The file can be used for offline analysis, debugging, or re-ingestion into a different system. In a production system, the file would be replaced by a message queue (Kafka, etc.), but the dual-write pattern demonstrates the same principle.

### Data Flow

1. `EventGenerator` runs on a 2-second schedule, driving 5 `EndpointSimulator` instances
2. Each simulator produces events — mostly normal, but periodically triggers an **attack chain** (correlated multi-stage attacks following MITRE ATT&CK patterns)
3. Events pass through the **processing pipeline** (Chain of Responsibility):
   - `TimestampNormalizationStage` — ensures millisecond-precision ISO 8601
   - `DenylistFilterStage` — drops `system_idle_process`, `svchost.exe`
   - `AlertClassificationStage` — sets `is_alert` based on `alert_score` presence
   - `AnomalyDetectionStage` — tracks frequency patterns via Welford's online algorithm
4. Processed events are written to JSONL and routed to databases
5. SSE subscribers receive events in real time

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
  "count": 1
}
```

### Additional Endpoints

| Endpoint | Description |
|----------|-------------|
| `/api/v1/stream` | SSE real-time event stream (ADMIN, ANALYST) |
| `/dashboard` | Live threat dashboard (no auth) |
| `/swagger-ui.html` | Interactive API documentation |
| `/actuator/health` | Health check |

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
| `GET /api/v1/stream` | Allowed | Allowed | 401 |

### Hardcoded Test Users

| Username | Password | Role |
|----------|----------|------|
| `admin` | `admin123` | ADMIN |
| `analyst` | `analyst123` | ANALYST |

### Security Filters (execution order)

`Request → RateLimitingFilter (60 req/min per IP) → JwtAuthenticationFilter → AuditLoggingFilter → Controller`

---

## Design Decisions

### Why MITRE ATT&CK technique IDs for alert reasons?
Real EDR products map detections to ATT&CK. Using actual technique IDs (T1059.001, T1003.001, etc.) makes the simulated data look realistic and demonstrates domain familiarity. The `MitreAttackTechnique` enum maps technique → tactic → processes → alert reason template.

### Why weighted alert scoring instead of random integers?
A random `alert_score` between 1-100 has no analytical value. The `AlertScoreCalculator` derives scores from five weighted factors (process rarity, time of day, MITRE tactic severity, anomaly z-score, parent process suspicion). This means high-scoring alerts are *explainably* high-scoring — the `scoreBreakdown` in the API response shows exactly why.

### Why attack chains instead of random alert events?
Real attacks are correlated sequences (recon → execution → credential access → exfiltration). The `EndpointSimulator` state machine periodically triggers multi-stage attack chains so the alert data tells a story, not random noise. Each chain's events share an `attackChainId` for correlation.

### Why PostgreSQL + MongoDB (not just one)?
The spec requires two distinct stores. Non-alert events are relational and benefit from SQL aggregation queries (GROUP BY endpoint_id, event_type). Alert events have variable schema (scoreBreakdown, MITRE metadata) and benefit from MongoDB's flexible document model with compound indexes on `{endpointId, alertScore}`.

### Why SSE instead of WebSockets?
SSE is simpler, works over HTTP/1.1, and is sufficient for server→client event streaming. The dashboard only needs to receive events, not send them. One less dependency, one less thing to debug.

---

## What I'd Do With More Time

- **Kafka** instead of direct database writes — decouple generation from ingestion
- **Redis caching** on the summary endpoint — it's doing GROUP BY on every request
- **Pagination** on the alerts endpoint with cursor-based pagination
- **Alerting rules engine** — configurable thresholds that trigger webhook notifications
- **Attack chain visualization** — timeline view showing how chain stages correlate
- **Metrics** — Micrometer counters for events/sec, alerts/sec, pipeline latency
- **Integration tests with Testcontainers** — real PG + Mongo in CI
- **mTLS** between services in production deployment

---

## Project Structure

```
src/main/java/com/endpointsecurity/pipeline/
├── EndpointSecurityApplication.java     Entry point
├── domain/model/                        Core domain (SecurityEvent, EventType, MitreAttackTechnique)
├── generator/                           Event generation (EndpointSimulator, AttackChainGenerator)
├── pipeline/                            Processing pipeline (4 stages, JSONL output, anomaly detection)
├── ingestion/                           Database ingestion (EventRouter, DataIngestionService)
├── persistence/                         Data access (PostgreSQL JPA, MongoDB documents)
├── api/                                 REST controllers, DTOs, exception handling
├── service/                             Business logic (SummaryService, AlertService)
├── security/                            JWT auth, RBAC, rate limiting, audit logging
└── config/                              Spring configuration
```

---

*Built with Java 21, Spring Boot 3.4, PostgreSQL, MongoDB, and Docker Compose.*
