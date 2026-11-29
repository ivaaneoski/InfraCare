# InfraCare Database Schema

PostgreSQL `17.12-alpine` stores all control-plane state, managed by Flyway migrations in [V1__init_schema.sql](file:///d:/Programming/InfraCare/apps/api/src/main/resources/db/migration/V1__init_schema.sql) and [V2__grants_and_seed.sql](file:///d:/Programming/InfraCare/apps/api/src/main/resources/db/migration/V2__grants_and_seed.sql).

## Core Tables (23 Tables)

- **Identity & Auth**: `app_user`
- **Inventory & Topology**: `customer`, `service`, `service_dependency`, `service_slo`
- **Incidents & Workflow**: `incident`, `incident_comment`, `incident_link`, `saved_filter`, `sla_policy`, `post_incident_review`
- **Alerting & Suppression**: `alert_event`, `maintenance_window`, `pipeline_heartbeat`
- **Recovery Worker**: `worker_task` (partial unique index `ux_worker_task_active_service` prevents concurrent active recovery tasks per service)
- **Diagnostics & Knowledge**: `runbook`, `knowledge_article`, `service_ticket`, `service_ticket_note`
- **Operations & Audit**: `audit_event`, `notification`, `notification_outbox`, `health_probe_sample`

## Key Integrity Controls

1. **Active Incident Deduplication**: `ux_incident_active_dedupe` partial unique index prevents duplicate non-terminal incidents for identical `dedupe_key`.
2. **Append-Only Immutable Audit Log**: Trigger `trg_audit_event_immutable` blocks `UPDATE` and `DELETE` on `audit_event`. Sequential rows are linked via SHA-256 `prev_hash` / `event_hash` guarded by PostgreSQL `pg_advisory_xact_lock`.
3. **Concurrent Worker Claim Safety**: Workers claim `APPROVED` tasks atomically via `UPDATE worker_task ... WHERE id = (SELECT id ... FOR UPDATE SKIP LOCKED LIMIT 1) RETURNING *`.
4. **Full-Text Search**: GIN `tsvector` indexes on `incident`, `service_ticket`, and `knowledge_article`.
5. **Separated Database Roles**: `infracare_api` owns runtime API operations; `infracare_worker` is restricted to `worker_task`, read-only `service`, and `audit_event` insert/select.
