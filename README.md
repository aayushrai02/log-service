# Log Search Service

A centralized log search platform built with Spring Boot, Kafka, and Elasticsearch. Services publish structured log events to Kafka; a consumer indexes them into Elasticsearch for fast, filterable search.

## Why this exists

Managed solutions like GCP Logging, Datadog, and Splunk solve this problem in production. This project implements the same core architecture from scratch — structured ingestion via a message queue, persistent storage, and full-text search — to demonstrate how those systems work under the hood.

## Architecture

```
Your services
     │
     ▼
POST /logs/ingest
     │
     ▼
 Kafka (log-events topic)
     │
     ▼
LogEventConsumer
     │
     ├──► H2 Database   (source of truth, raw storage)
     └──► Elasticsearch (indexed for fast search)
                │
                ▼
        GET /logs/search
```

The REST endpoint is a thin ingest gateway — it only publishes to Kafka. Kafka is the primary write path, so if Elasticsearch is slow or down, events are still safely queued.

## Tech Stack

| Layer | Technology |
|-------|-----------|
| Framework | Spring Boot 3.2.5 (Java 21) |
| Messaging | Apache Kafka |
| Search | Elasticsearch |
| Storage | H2 (in-memory) |
| Build | Gradle 8.5 |

## Prerequisites

- Java 21
- Elasticsearch on `http://localhost:9200`
- Kafka broker on `localhost:9092`

Start both with Docker:
```bash
# Elasticsearch
docker run -d -p 9200:9200 -e "discovery.type=single-node" -e "xpack.security.enabled=false" elasticsearch:8.13.0

# Kafka (with Zookeeper)
docker run -d -p 9092:9092 \
  -e KAFKA_ZOOKEEPER_CONNECT=zookeeper:2181 \
  -e KAFKA_ADVERTISED_LISTENERS=PLAINTEXT://localhost:9092 \
  confluentinc/cp-kafka:latest
```

H2 is in-memory — no setup required.

## Running

```bash
./gradlew bootRun
```

Service starts on port **8080**.

## API

### Ingest a log event
```
POST /logs/ingest
```
Publishes the event to Kafka. Returns `202 Accepted` immediately.

```bash
curl -X POST http://localhost:8080/logs/ingest \
  -H "Content-Type: application/json" \
  -d '{
    "level": "ERROR",
    "service": "payment-service",
    "message": "Payment failed for orderId=9182, reason: insufficient funds",
    "traceId": "trace-abc-123"
  }'
```

---

### List recent logs (last 100, newest first)
```
GET /logs
```
Reads from H2 — fast, no Elasticsearch dependency.

```bash
curl http://localhost:8080/logs
```

---

### Search logs
```
GET /logs/search
```
Queries Elasticsearch. All parameters are optional — combine freely.

| Parameter | Type | Description |
|-----------|------|-------------|
| `keyword` | string | Full-text search on the message field |
| `level` | string | Exact filter: `INFO`, `WARN`, `ERROR`, `DEBUG` |
| `service` | string | Exact filter by service name |
| `from` | ISO 8601 | Start of time range e.g. `2024-01-01T00:00:00Z` |
| `to` | ISO 8601 | End of time range |

```bash
# Find all errors from payment-service
curl "http://localhost:8080/logs/search?level=ERROR&service=payment-service"

# Full-text keyword search
curl "http://localhost:8080/logs/search?keyword=insufficient+funds"

# Combined: keyword + level + time range
curl "http://localhost:8080/logs/search?keyword=timeout&level=ERROR&from=2024-01-01T00:00:00Z"
```

## Log Event Schema

```json
{
  "level":   "ERROR",
  "service": "payment-service",
  "message": "Payment failed for orderId=9182",
  "traceId": "trace-abc-123"
}
```

| Field | Description |
|-------|-------------|
| `level` | Severity: `INFO`, `WARN`, `ERROR`, `DEBUG` |
| `service` | Name of the service emitting the log |
| `message` | The log message — full-text searchable |
| `traceId` | Distributed trace ID for correlating logs across services |

`id` and `timestamp` are assigned automatically on the server side.

## Project Structure

```
src/main/java/com/example/searchservice/
├── SearchServiceApplication.java
├── controller/
│   └── LogEventController.java     # REST endpoints
├── service/
│   └── LogEventService.java        # Business logic + ES search queries
├── model/
│   ├── LogEventRequest.java        # DTO (REST input + Kafka payload)
│   ├── LogEvent.java               # JPA entity (H2)
│   └── LogEventDocument.java       # Elasticsearch document
├── repository/
│   ├── LogEventRepository.java     # JPA repository
│   └── LogEventSearchRepository.java
└── kafka/
    ├── LogEventProducer.java       # Serializes + publishes to Kafka
    └── LogEventConsumer.java       # Receives from Kafka → saves to H2 + ES
```

## What this demonstrates

- **Event-driven ingestion** — REST endpoint decoupled from storage via Kafka
- **Dual storage** — H2 as the source of truth, Elasticsearch optimized for search
- **Full-text + filter search** — Elasticsearch bool query with `must` (keyword match) and `filter` (level, service, time range)
- **Distributed tracing support** — `traceId` field for correlating logs across services
- **The ELK stack pattern** — this is a simplified version of what Logstash + Elasticsearch + Kibana does
