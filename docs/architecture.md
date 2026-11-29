# InfraCare Architecture

InfraCare is structured as a modular monolith backend paired with an isolated recovery worker, a React TypeScript operations frontend, and an observability/lab Docker stack.

## Modules & Services

- [libs/contracts](file:///d:/Programming/InfraCare/libs/contracts/pom.xml): Plain-Java domain enums, action catalogue loader (`ActionCatalogueLoader`), and SHA-256 audit hash calculator (`AuditHashCalculator`). Zero Spring Web or JPA dependencies (enforced via ArchUnit).
- [apps/api](file:///d:/Programming/InfraCare/apps/api/pom.xml): Spring Boot `4.2.0` API organized into acyclic feature modules under `com.infracare.api.*`:
  - `common`: clock configuration, domain exceptions, RFC 7807 `ProblemDetail` handler, `X-Correlation-ID` filter, health/ready endpoints, SSE event stream (`/api/v1/events/stream`).
  - `security`: Spring Security session auth + SPA CSRF (`CookieCsrfTokenRepository`), 5-attempt lockout, bcrypt hashing, role hierarchy (`ADMIN > LEAD > ENGINEER > VIEWER`), Alertmanager webhook HTTP Basic filter chain.
  - `inventory`: customers, services, dependency graph (DFS cycle detection, SSRF URL allowlist), health probes.
  - `alerting`: Alertmanager v4 webhook ingest (idempotency + dedupe + maintenance suppression + reopen), Prometheus query client, `PipelineWatchdogService`.
  - `incident`: strict `IncidentStateMachine`, SLA calculator, saved filters, manual creation, timeline, impact graph, bidirectional `CAUSED_BY_UPSTREAM` correlation.
  - `diagnostic`: log redaction, YAML runbook loader (`demo/runbooks/*.yml`), automatic snapshot port.
  - `recovery`: catalogue loader (`deploy/recovery-actions.yml`), four-eyes request/approve/reject/cancel, post-recovery verification scheduler (`RECOVERY_VERIFIED` / `RECOVERY_FAILED`).
  - `maintenance`, `ticket`, `review`, `notification` (outbox + SMTP), `report`, `audit`, `lab`.
- [apps/worker](file:///d:/Programming/InfraCare/apps/worker/pom.xml): Restricted worker claiming `APPROVED` tasks via PostgreSQL `UPDATE ... FOR UPDATE SKIP LOCKED RETURNING *`, communicating with Docker only through `socket-proxy` (`tecnativa/docker-socket-proxy`), validating catalogue allowlist, approval status/expiry, four-eyes rule, and `infracare.lab=true` label before executing.
- [apps/web](file:///d:/Programming/InfraCare/apps/web/package.json): Vite + React 18 + TypeScript + Ant Design 5 SPA served by `nginx:1.30.8-alpine`, proxying `/api/` and `/v3/api-docs` / `/swagger-ui` to `api:8080`.
- [demo/demo-service](file:///d:/Programming/InfraCare/demo/demo-service/pom.xml) & [demo/nginx-demo](file:///d:/Programming/InfraCare/demo/nginx-demo/Dockerfile): Isolated lab workloads with bounded fault-injection endpoints (`/lab/cpu-burn`, `/lab/latency`, `/lab/error-rate`).

## Topology Diagram

```mermaid
flowchart LR
  User["Operator Browser"] -->|"127.0.0.1:8080"| Web["apps/web Nginx SPA"]
  Web -->|"/api/* proxy (app net)"| API["apps/api Spring Boot"]
  API -->|"Control net (infracare_api role)"| DB[("Postgres 17 db-app")]
  API -->|"obs net"| Prom["Prometheus + Blackbox + Node Exporter"]
  API -->|"obs net SMTP"| Mail["Mailpit"]
  Worker["apps/worker"] -->|"control net (infracare_worker role)"| DB
  Worker -->|"socket-proxy net (no raw socket)"| Proxy["docker-socket-proxy"]
  Proxy -->|"containers allowlist"| Lab["Lab Net (nw-*, gx-*)"]
  Prom -->|"alerts"| AM["Alertmanager"]
  AM -->|"Basic Auth webhook"| API
```
