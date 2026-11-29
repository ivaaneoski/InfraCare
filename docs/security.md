# InfraCare Security Architecture

## Non-Negotiable Guardrails

1. **Docker Socket Isolation**:
   - `/var/run/docker.sock` is NEVER mounted into `apps/api`.
   - `apps/worker` connects only to `infracare-socket-proxy:2375` (`tecnativa/docker-socket-proxy:0.3.0`) with container-only read/restart permissions (`EXEC=0`, `IMAGES=0`, `NETWORKS=0`, `VOLUMES=0`).
   - Worker verifies container label `infracare.lab=true` prior to inspecting logs or restarting containers; core platform containers (`api`, `worker`, `db-app`, `prometheus`, `alertmanager`) cannot be targeted.
2. **No Shell Execution**:
   - `ProcessBuilder` and `Runtime.exec` are forbidden in `apps/api` and `apps/worker` (enforced by ArchUnit).
3. **Static Catalogue Allowlist & Four-Eyes Enforcement**:
   - Allowed recovery actions load strictly from [deploy/recovery-actions.yml](file:///d:/Programming/InfraCare/deploy/recovery-actions.yml).
   - `RecoveryService` blocks same-user approval (`FOUR_EYES_VIOLATION`, HTTP 403), enforces `approvalExpiresAt`, and validates `IncidentStatus` (`ACKNOWLEDGED` / `INVESTIGATING`).
   - `WorkerTaskProcessor` independently re-validates task type, catalogue allowlist, approval status/expiry, requester != approver, and `infracare.lab=true`.
4. **Authentication, CSRF & Rate/Lockout Protection**:
   - Password hashing uses BCrypt (`PasswordEncoder`).
   - `UserService` enforces account lockout after 5 consecutive failed logins.
   - Browser sessions use `SameSite` cookies + `CookieCsrfTokenRepository` (`X-XSRF-TOKEN`).
   - Alertmanager webhook `/api/v1/webhooks/**` is isolated on a separate stateless HTTP Basic filter chain (`ROLE_WEBHOOK`).
5. **SSRF, Redaction & Immutable Audit Log**:
   - Probe health check targets must use allowlisted hostnames and http/https schemes.
   - `LogRedactor` and `WorkerTaskProcessor` scrub passwords, bearer/basic tokens, API keys, and DSN credentials before persistence or return.
   - `audit_event` table has a PostgreSQL trigger blocking `UPDATE` and `DELETE` (`V1__init_schema.sql`) and links entries via a SHA-256 chain serialized with `pg_advisory_xact_lock`, verified via `GET /api/v1/audit/verify` (`ADMIN` only).
6. **Least-Privilege Database Roles**:
   - Migrations (`V2__grants_and_seed.sql`) create separate `infracare_api` and `infracare_worker` roles with restricted table grants.
