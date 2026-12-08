# Version 2 — Scalable Task Management API

Version 2 keeps the same endpoints and business rules as this repository (Version 1) and prepares the service for **more traffic** and **partial failures**: it runs as several instances, makes retries safe, and delivers task events reliably to other systems.

> This folder is an overview. The Version 2 source code is not part of this repository.

## Architecture

![Version 2 architecture](architecture.png)

**Request path:** Client → nginx load balancer → one of two Spring Boot instances → Redis (duplicate check) and PostgreSQL (data + outbox).

**Event path:** PostgreSQL outbox → circuit breaker → RabbitMQ queue → Egress Service → external systems. Messages that keep failing go to a dead letter queue.

## What changes from Version 1

### Scalability

- **Load balancer:** nginx on port `8000` sends each request to the less busy of two application instances (`least_conn`), on ports `8082` and `8083`.
- **Stateless instances:** any instance can serve any request, so capacity grows by adding instances.
- **Pagination:** list endpoints return pages (`page`, `size`, `sort`) instead of every row.
- **Larger connection pool:** 20 database connections per instance, addressing the bottleneck found in the Version 1 load test.

### Safe retries (idempotency)

- `POST /api/v1/tasks` requires an `Idempotency-Key` header, for example a UUID.
- The key is claimed in **Redis** with an atomic `SET NX` (30-second lock) and the response is stored for 24 hours.
- Retrying with the same key returns the original response instead of creating a duplicate task.
- A SHA-256 fingerprint of the body detects a key reused for a different request: `422 IDEMPOTENCY_KEY_REUSED`.
- A retry while the first request is still running receives `409 REQUEST_IN_PROGRESS`.

### Reliable events (transactional outbox)

- The task and its event are saved in the **same database transaction**, so an event is never lost or sent for a task that was not saved.
- A relay publishes pending events to **RabbitMQ** every 500 ms in batches of 200, with publisher confirms.
- `FOR UPDATE SKIP LOCKED` lets both instances run the relay without sending the same event twice.
- A nightly job removes published events older than 7 days.

### Resilience

- **Circuit breaker (Resilience4j):** if 50% of the last 10 publish attempts fail, publishing pauses for 15 seconds. Events wait safely in the outbox meanwhile.
- **Retries and dead letter queue:** a message is retried 3 times (after 1 s, then 2 s) and then moved to a dead letter queue for inspection.
- **Idempotent consumer:** processed event ids are recorded, so a redelivered message is handled only once.

### Egress Service

- Consumes task events from the queue and notifies external systems. Each instance runs one consumer, so the two instances share the work as competing consumers.
- Currently records each notification in the logs; real webhook delivery is the next step.

### Observability

- Optional **Datadog** agent for traces and metrics; the trace id is written into every log line.
- Actuator health checks for the database, Redis and RabbitMQ.

## Results

| Check | Result |
|---|---|
| Unit tests | 47, all passing (adds idempotency, hashing, outbox relay and cleanup tests) |
| Postman collection | 58 requests, 215 assertions, 0 failures |
| JMeter, 1,000 requests through the load balancer | **0 errors**, average 10.2 ms, p95 18 ms, p99 28 ms |
| Load distribution | 498 requests to instance 1, 503 to instance 2 |
| Event delivery | 500 events created, 500 published, 500 consumed, 0 in the dead letter queue |

## Version 1 vs Version 2

| Concern | Version 1 | Version 2 |
|---|---|---|
| Instances | 1 | 2 behind nginx |
| Duplicate `POST` on retry | Creates a second task | Returns the original response |
| Notifications | — | Outbox + RabbitMQ + Egress Service |
| Message broker down | — | Circuit breaker opens, events wait in the outbox |
| Failed messages | — | Retried 3 times, then dead letter queue |
| List endpoints | Full list | Paginated |
| Monitoring | Actuator, request id in logs | Plus Datadog traces and metrics |

## Upcoming improvements

- **Webhook delivery:** the Egress Service will POST signed (HMAC) events to registered subscriber URLs, with retries and per-subscriber status.
- **Security:** authentication and role-based authorisation with Spring Security and JWT.
- **Rate limiting:** per-client request limits at the load balancer.
- **Caching:** Redis cache for frequently read tasks and users.
- **Integration tests:** Testcontainers for PostgreSQL, Redis and RabbitMQ in CI.
- **Deployment:** container images and Kubernetes with automatic scaling of instances.
- **Database scaling:** read replicas and PgBouncer connection pooling.
- **Alerting:** Datadog dashboards and alerts for latency, error rate and dead letter queue size.
