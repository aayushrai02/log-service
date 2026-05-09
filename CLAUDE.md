# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Commands

```bash
# Build
./gradlew build

# Run application (port 8080)
./gradlew bootRun

# Run tests
./gradlew test

# Run a single test class
./gradlew test --tests "com.search.logservice.SomeTestClass"

# Start infrastructure (Kafka, Zookeeper, Elasticsearch)
docker compose -f docker/docker-compose.yml up -d

# Stop infrastructure
docker compose -f docker/docker-compose.yml down
```

## Architecture

This is a **log aggregation service** modeled after Datadog/Splunk. The write path is fully event-driven:

```
POST /logs/ingest → Kafka (log-events) → LogEventConsumer → H2 + Elasticsearch
```

**Dual storage design:**
- **H2** (in-memory JPA) is the source of truth — serves `GET /logs` (last 100 by timestamp DESC)
- **Elasticsearch** is the search index — serves `GET /logs/search` (BoolQuery with highlighting, pagination, filtering)

**Kafka topology:**
- Main topic `log-events`: 3 partitions, concurrency=3 consumers
- DLQ topic `log-events-dlq`: failed messages land here (deserialization errors or save failures)
- Producer uses service name as partition key

**Idempotency:** `LogEventService.computeDocId()` generates a deterministic SHA-256 doc ID (first 32 chars) to prevent duplicate Elasticsearch indexing on consumer retry.

**Elasticsearch field mapping** (`LogEventDocument`):
- `level`, `service`, `traceId` → `keyword` (exact match / filter)
- `message` → `text` with English analyzer (stemming, used for full-text `must` clause + highlighting)
- `timestamp` → `date` with `date_optional_time` format

**Metrics** (Micrometer / Prometheus via `/actuator/prometheus`):
- `log.ingest.total` — incremented on each Kafka publish
- `log.es.indexing.failures` — incremented when Elasticsearch indexing fails

## Key Files

| File | Role |
|------|------|
| `LogEventService.java` | Core business logic: publish, save (H2 + ES), search |
| `LogEventConsumer.java` | Kafka consumer — deserializes, saves, routes to DLQ on failure |
| `LogEventProducer.java` | Kafka producer — serializes LogEventRequest to JSON |
| `LogEventDocument.java` | Elasticsearch document with field mapping annotations |
| `LogEventController.java` | REST layer — CORS enabled for `http://localhost:5173` |
| `KafkaConfig.java` | Topic beans (log-events: 3 partitions, DLQ: 1 partition) |
| `GlobalExceptionHandler.java` | `@RestControllerAdvice` — 400 on validation, 500 on generic errors |

## Configuration

All config lives in `src/main/resources/application.yml`. No environment variables are used; infrastructure is expected at localhost defaults:
- Elasticsearch: `http://localhost:9200` (security disabled)
- Kafka: `localhost:9092`
- H2 console: `http://localhost:8080/h2-console` (JDBC URL: `jdbc:h2:mem:searchdb`, user: `sa`)

## API

```
POST /logs/ingest          # Publishes to Kafka, returns 202
GET  /logs                 # Last 100 logs from H2
GET  /logs/search          # Elasticsearch search
     ?keyword=&level=&service=&from=&to=&page=&size=&sort=
```

Log event payload: `{ "level": "ERROR|WARN|INFO|DEBUG", "service": "", "message": "", "traceId": "" }` — all fields required. `id` (UUID) and `timestamp` (Instant) are auto-assigned.
