# InfraCare Operations Guide

## Task Runner (`infracare.ps1` / `Makefile`)

- `.\infracare.ps1 preflight` - Verify host prerequisites (Java 21, Node 20+, Docker/Compose).
- `.\infracare.ps1 setup` - Generate `.env` passwords/tokens and Alertmanager webhook secret if missing.
- `.\infracare.ps1 up -Profile <core|observability|full>` - Build & start Compose stack and wait for all container health checks.
- `.\infracare.ps1 status` - Show live container statuses.
- `.\infracare.ps1 down` / `.\infracare.ps1 purge` - Stop stack or remove stack + volumes.
- `.\infracare.ps1 test` - Run Maven formatting/tests and Vitest web tests.
- `.\infracare.ps1 inject -Scenario <A..G>` / `.\infracare.ps1 reset` - Trigger or reset lab fault scenarios.
- `.\infracare.ps1 demo` - Execute Scenario A end-to-end.

## Seeded Local Accounts

Configured in `.env` during `.\infracare.ps1 setup`:
- `admin` (`ADMIN`)
- `e.lead` (`LEAD`)
- `e.eng` (`ENGINEER`)
- `viewer` (`VIEWER`)

## Verification Endpoints

- Web UI: `http://127.0.0.1:8080`
- Prometheus: `http://127.0.0.1:9090`
- Alertmanager: `http://127.0.0.1:9093`
- Grafana: `http://127.0.0.1:3000`
- Mailpit: `http://127.0.0.1:8025`
