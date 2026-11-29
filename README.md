# InfraCare

**Customer-facing incident triage, SLA tracking, and guarded self-healing platform** built with Java 21, Spring Boot 4.2, PostgreSQL 17, React 18, TypeScript, Ant Design 5, Prometheus, Alertmanager, Blackbox Exporter, Grafana, and Mailpit.

## Architecture

```mermaid
flowchart TB
  Browser["Operator Web UI (React + Ant Design 5)"] -->|"127.0.0.1:8080"| Web["Nginx SPA & Reverse Proxy (infracare-web)"]
  Web -->|"/api/v1/* & /v3/api-docs"| API["Spring Boot Modular Monolith (infracare-api)"]
  API -->|"Control Net"| PG[("PostgreSQL 17 (infracare-db-app)")]
  API -->|"SMTP (obs net)"| Mail["Mailpit"]
  Worker["Recovery Worker (infracare-worker)"] -->|"FOR UPDATE SKIP LOCKED"| PG
  Worker -->|"Allowlisted Container Ops"| Proxy["Docker Socket Proxy"]
  Proxy -->|"infracare.lab=true only"| Lab["Lab Workloads (Northwind / Globex)"]
  Prom["Prometheus + Exporters"] -->|"Alerts"| AM["Alertmanager"]
  AM -->|"HTTP Basic Auth Webhook"| API
```

## Key Features

- **Customer & Dependency Inventory**: Customers, typed services (`WEB`, `API`, `DATABASE`, `HOST`, `PLATFORM`), directed dependency graphs with DFS cycle detection, and SSRF-allowlisted HTTP/TCP probing.
- **Reliable Alert Ingestion**: Alertmanager v4 webhook ingestion with idempotent alert deduplication, maintenance window suppression, auto-reopen within cooldown, and bidirectional upstream outage correlation (`CAUSED_BY_UPSTREAM`).
- **Four-Eyes Recovery & Socket-Proxy Isolation**: Static recovery action catalogue (`deploy/recovery-actions.yml`), requester != approver enforcement, approval TTL, restricted worker re-validation, `infracare.lab=true` container targeting check, and post-recovery health verification (`RECOVERY_VERIFIED`).
- **Cryptographically Verifiable Audit Chain**: Immutable `audit_event` PostgreSQL table linked via SHA-256 hash chaining (`pg_advisory_xact_lock`) and verified on `/api/v1/audit/verify`.
- **Operations Console & Reporting**: Overview telemetry, Incident Workspace, Kanban Board, Services & Dependencies, Tickets, Knowledge Base, Reports (SLA, SLO, availability, noisy alerts), Lab Fault Controls, and Admin Audit/User Management.

## Quick Start

```powershell
# 1. Verify toolchain prerequisites (JDK 21, Node 20+, Docker/Compose)
.\infracare.ps1 preflight

# 2. Generate local .env passwords and webhook secret
.\infracare.ps1 setup

# 3. Build and start the full stack (16 containers)
.\infracare.ps1 up -Profile full

# 4. Run end-to-end Scenario A demo (stop storefront -> alert -> request -> approve -> recover -> verify)
.\infracare.ps1 demo

# 5. Run unit and UI tests
.\infracare.ps1 test
```

## Access URLs (Localhost Bind)

- InfraCare Web UI: http://127.0.0.1:8080 (`admin`, `e.lead`, `e.eng`, `viewer` - see `.env` for generated passwords)
- OpenAPI Schema / Swagger UI: http://127.0.0.1:8080/v3/api-docs and http://127.0.0.1:8080/swagger-ui.html
- Prometheus: http://127.0.0.1:9090
- Alertmanager: http://127.0.0.1:9093
- Grafana: http://127.0.0.1:3000
- Mailpit: http://127.0.0.1:8025

## Documentation Index

- [Architecture](file:///d:/Programming/InfraCare/docs/architecture.md)
- [Security](file:///d:/Programming/InfraCare/docs/security.md)
- [API Reference](file:///d:/Programming/InfraCare/docs/api.md)
- [Database Schema](file:///d:/Programming/InfraCare/docs/database.md)
- [Alerting](file:///d:/Programming/InfraCare/docs/alerting.md)
- [SLOs & SLAs](file:///d:/Programming/InfraCare/docs/slo.md)
- [Operations](file:///d:/Programming/InfraCare/docs/operations.md)
- [Demo Script](file:///d:/Programming/InfraCare/docs/demo-script.md)
- [Troubleshooting](file:///d:/Programming/InfraCare/docs/troubleshooting.md)
- [Cloud Deployment](file:///d:/Programming/InfraCare/docs/cloud-deployment.md)
- [Resource Usage](file:///d:/Programming/InfraCare/docs/resource-usage.md)
- [Test Report](file:///d:/Programming/InfraCare/docs/test-report.md)
- [Implementation Status](file:///d:/Programming/InfraCare/docs/implementation-status.md)
