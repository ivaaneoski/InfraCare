# InfraCare Test Report

All results below are from actual executions observed in this workspace environment (Windows 11 host with Temurin JDK `21.0.13.1+2`, Node `v20.14.0`, and WSL2 Ubuntu Docker Engine `29.1.3` / Compose `v5.1.4`).

## 1. Automated Unit, Security, and Architecture Tests (`.\infracare.ps1 test`)

Executed after the final code edit (`Spotless` clean + `mvnw -B verify` + `npm test`, exit code `0`):

| Module | Test Suite | Tests | Result | Notes |
|---|---|---|---|---|
| `libs/contracts` | `ActionCatalogueLoaderTest` | 2 | Passed (2/2) | Catalogue parsing & negative validation |
| `apps/api` | `ArchitectureRulesTest` | 7 | Passed (7/7) | Acyclic packages, controller/repo isolation, no raw shell execution, no JPA entities in DTOs |
| `apps/api` | `AlertWebhookSecurityTest` | 3 | Passed (3/3) | Webhook HTTP Basic vs session isolation |
| `apps/api` | `SecurityAuthorizationTest` | 3 | Passed (3/3) | Role hierarchy & endpoint authorization |
| `apps/api` | `IncidentStateMachineTest` | 3 | Passed (3/3) | Allowed & disallowed incident state transitions |
| `apps/api` | `SlaCalculatorTest` | 1 | Passed (1/1) | Acknowledge/resolve SLA evaluation |
| `apps/api` | `InventoryServiceTest` | 2 | Passed (2/2) | DFS cycle guard & SSRF allowlist |
| `apps/api` | `RecoveryServiceTest` | 2 | Passed (2/2) | Allowlist, four-eyes check |
| `apps/api` | `LogRedactorTest` | 2 | Passed (2/2) | Secret/token/DSN redaction |
| `apps/api` | `RunbookLoaderTest` | 2 | Passed (2/2) | YAML runbook validation |
| `apps/api` | `ReportServiceTest` | 1 | Passed (1/1) | MTTA/MTTR summary calculations |
| `apps/api` | `LogSafetyTest` | 1 | Passed (1/1) | Sensitive field non-logging |
| `apps/worker` | `WorkerArchitectureTest` | 1 | Passed (1/1) | No `ProcessBuilder` / `Runtime.exec` |
| `apps/worker` | `WorkerTaskProcessorTest` | 4 | Passed (4/4) | Catalogue/label/expiry/four-eyes checks & redaction |
| `demo/demo-service` | `DemoServiceSmokeTest` | 1 | Passed (1/1) | Context & info endpoint |
| `demo/demo-service` | `LabFaultControllerTest` | 3 | Passed (3/3) | Fault injection & token guard |
| `apps/web` | `Components.test.tsx` (Vitest) | 5 | Passed (5/5) | Lozenges, empty state, error banners |

> Note: On the bare Windows host without native Docker Desktop, the 5 Failsafe `*IT.java` tests are annotated `@Testcontainers(disabledWithoutDocker = true)` and were skipped (`Skipped: 5`). They were executed inside a WSL2 Linux Docker container with `/var/run/docker.sock` mounted (Section 2).

## 2. Testcontainers Integration Tests (WSL2 Docker `postgres:17.12-alpine`)

Executed inside `eclipse-temurin:21.0.13.1_2-jdk-noble` container against `/var/run/docker.sock` (`BUILD SUCCESS`, exit code `0`):

| Integration Suite | Tests | Result | Verified Behaviour |
|---|---|---|---|
| `FlywayAndAuditIT` | 3 | Passed (3/3) | Flyway `V1` & `V2` migrations, `audit_event` immutability trigger (`UPDATE`/`DELETE` blocked), SHA-256 chain validation |
| `AlertWebhookIT` | 1 | Passed (1/1) | Alertmanager v4 unmapped ignore, dedupe, concurrent webhook delivery, maintenance suppression, reopen & resolve |
| `WorkerClaimIT` | 1 | Passed (1/1) | 4-thread concurrent `UPDATE ... FOR UPDATE SKIP LOCKED` claim safety & four-eyes `DomainException` rejection |

## 3. Live Compose Stack & End-to-End Verification (`16` Containers)

- **Compose Stack Startup (`.\infracare.ps1 up -Profile full`)**: All 16 containers running and healthy; Prometheus `up = 1` across all 13 scrape targets (`infracare-api`, `infracare-worker`, `blackbox-http`, `blackbox-tcp`, `demo-apps`, `node`, `prometheus`, `alertmanager`, `grafana`).
- **Pipeline Watchdog & OpenAPI**: `/api/v1/system/pipeline-status` reported `healthy: true, degraded: false`; `/v3/api-docs` returned HTTP `200` (`63,648` bytes).
- **Scenario A End-to-End (`.\infracare.ps1 demo`)**: Stopped `infracare-nw-storefront` -> Prometheus `ServiceEndpointDown` -> Alertmanager created `INC-0008 (OPEN)` -> `e.eng` requested `restart-nginx-demo` (`REC-0001`) -> `e.lead` approved -> worker restarted ONLY `infracare-nw-storefront` (verified `infracare-api`, `infracare-db-app`, `infracare-nw-orders-api` `StartedAt` unchanged) -> API verified health -> `INC-0008 RESOLVED (resolutionType=RECOVERY_VERIFIED)` -> Mailpit received SMTP notifications -> `GET /api/v1/audit/verify` returned `{"valid":true,"totalEvents":37}`.
- **Four-Eyes Rejection Check**: Same-user approval attempted by requester returned HTTP `403` `FOUR_EYES_VIOLATION`.
- **Scenarios C, F, G**: Verified `cpu-burn` active (`cpuBurnActive: true`), `latency` (`1500ms` delay -> `/api/info` `HTTP 200` in `2,576 ms`), `error-rate` (`100%` -> `/api/info` `HTTP 503`), and clean `.\infracare.ps1 reset` restoring `HTTP 200`.
- **Scenario D**: Stopped `infracare-nw-orders-db` -> created `INC-0013 (OPEN)` with impact summary `downstreamServices=2, downstreamIncidents=2`, followed by clean reset back to 16 healthy containers.
- **Browser UI E2E (`apps/web/e2e/scenario-a.spec.ts` via Chrome)**: `1 passed (5.7s)` — logged in as `admin`, navigated `/overview`, `/incidents`, `/incidents/:id`, `/board`, `/customers`, `/services`, `/tickets`, `/knowledge`, `/reports` (including `/api/v1/reports/availability?window=7d`), `/lab`, and `/admin` + triggered chain verification with zero uncaught page errors, zero post-login console errors, and zero HTTP `5xx` responses.
- **Frontend Lint & Build (`apps/web`)**: `npm run lint` (`eslint src` with [eslint.config.mjs](file:///d:/Programming/InfraCare/apps/web/eslint.config.mjs)), `npm run build`, and `npm test` (`5/5`) passed (`exit 0`).

## 4. GitHub Actions CI/CD Verification

- **CI (`ci.yml`)**: Verified passing on GitHub Actions (`backend` `./mvnw -B verify` including Testcontainers ITs, `frontend` lint/build/test, `compose` config & image build).
- **CodeQL (`codeql.yml`)**: Verified passing on GitHub Actions for `java-kotlin` and `javascript-typescript`.
- **Release Images (`release.yml`)**: Verified multi-arch (`linux/amd64`, `linux/arm64`) builds, GHCR image pushes, Trivy `CRITICAL,HIGH` scans, and SARIF uploads passing for all 4 images (`api`, `worker`, `web`, `demo-service`) starting at tag `v0.1.5` (`BouncyCastle 1.87` + `Guava 33.7.2-jre` + OS package upgrades).

## 5. Known Environment Limitations / Unverified Items

- Docker runs via WSL2 Ubuntu Docker Engine `29.1.3` rather than native Docker Desktop for Windows; `buildx` plugin is absent (legacy Docker builder handles all `Dockerfile` builds cleanly).
- Antigravity built-in `browser` subagent could not attach because `chrome_devtools` MCP is not active on this host; live Chrome UI E2E verification was executed directly via Playwright (`channel: 'chrome'`).
- Cloud VM deployment ([docker-compose.cloud.yml](file:///d:/Programming/InfraCare/docker-compose.cloud.yml), Caddy TLS, Linux deploy scripts, and `.github/workflows/deploy.yml`) was authored and checked syntactically, but not executed against a remote cloud VM.
