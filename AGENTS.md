# InfraCare — Coding Agent Rules

1. Follow `InfraCare_Project_Specification_v2.md` (when present locally) and `docs/adr/` as the architectural source of truth.
2. Priority order on conflict: Safety & Security -> Acceptance Criteria -> Functional Requirements -> UI Specification -> Everything else.
3. Truthfulness rule: never claim a feature, test, or integration works unless executed and observed in this environment. Never fabricate metrics, test results, or incidents.
4. Security non-negotiables:
   - Never mount `/var/run/docker.sock` into `apps/api`.
   - Never use `ProcessBuilder` or `Runtime.exec` in `apps/api` or `apps/worker`.
   - Recovery actions MUST come only from `deploy/recovery-actions.yml`, never from database rows or request strings.
   - Worker MUST re-validate task type, catalogue allowlist, approval status/expiry, four-eyes rule, and `infracare.lab=true` label before executing.
   - Never log passwords, tokens, session IDs, or connection strings.
5. Architecture boundaries (enforced by ArchUnit):
   - Controllers MUST NOT access repositories directly.
   - `domain` MUST NOT depend on `web`.
   - JPA entities MUST NOT appear in controller signatures; use DTO records.
   - `libs/contracts` MUST contain plain Java only (no Spring Web, no JPA).
6. Maintain `docs/implementation-status.md` and `docs/test-report.md` with honest evidence.
7. Never commit `.env`, generated secrets, `InfraCare_Project_Specification_v2.md`, or `IMPLEMENTATION_STATUS.md`.
