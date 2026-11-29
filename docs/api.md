# InfraCare API Reference

Base URL (via Vite proxy or nginx): `/api/v1`. OpenAPI 3 JSON schema: `/v3/api-docs` (`63,648` bytes). Interactive UI: `/swagger-ui.html`.

All mutating authenticated endpoints require a session cookie + `X-XSRF-TOKEN` header matching the `XSRF-TOKEN` cookie (`GET /api/v1/auth/csrf`).

## Endpoints by Domain

### Auth & Users
- `GET /api/v1/auth/csrf` - Issue CSRF token cookie + JSON `{ headerName, token }`.
- `POST /api/v1/auth/login` - Session login with username/password (lockout after 5 failures).
- `POST /api/v1/auth/logout` - Invalidate session.
- `GET /api/v1/auth/me` - Current authenticated user DTO.
- `GET /api/v1/auth/assignees` - Assignable users.
- `GET|POST|PATCH /api/v1/admin/users` - Manage users and roles (`ADMIN`).

### Health & Monitoring
- `GET /api/v1/health` - Liveness JSON `{ status, timestamp }`.
- `GET /api/v1/ready` - Readiness JSON `{ status, database }`.
- `GET /api/v1/overview` - Dashboard summary (service health counts, open incident severity counts, SLA risk list, recent audit activity, pipeline status).
- `GET /api/v1/system/pipeline-status` - Watchdog heartbeat freshness and Prometheus/Alertmanager health.
- `GET /api/v1/monitoring/summary` - Combined Prometheus targets, firing alerts, and ingest metrics.
- `POST /api/v1/webhooks/alertmanager` - Alertmanager v4 webhook ingest (HTTP Basic Auth).
- `GET /api/v1/events/stream` - Server-Sent Events stream for live incident & recovery updates.

### Inventory
- `GET|POST /api/v1/customers`, `GET|PATCH /api/v1/customers/{id}`
- `GET|POST /api/v1/services`, `GET|PATCH /api/v1/services/{id}`, `POST /api/v1/services/{id}/probe`
- `GET|POST|DELETE /api/v1/services/{id}/dependencies`

### Incidents, Diagnostics & SLA
- `GET|POST /api/v1/incidents` (supports filters `customerId`, `serviceId`, `status`, `severity`, `priority`, `activeOnly`, `q`, `page`, `size`, `sort`)
- `GET /api/v1/incidents/{id}`
- `POST /api/v1/incidents/{id}/{acknowledge,assign,priority,transition,comments,links}`
- `GET /api/v1/incidents/{id}/{diagnostics,impact,timeline,review}`
- `POST /api/v1/incidents/{id}/diagnostics/refresh`
- `GET|POST|DELETE /api/v1/saved-filters`, `GET|PATCH /api/v1/sla-policies`

### Recovery & Lab
- `GET /api/v1/recovery/actions` - Static allowlisted actions from `deploy/recovery-actions.yml`.
- `POST /api/v1/incidents/{id}/recovery-requests` - Request action (`ENGINEER+`).
- `POST /api/v1/recovery-requests/{id}/{approve,reject,cancel}` - Approval enforces `LEAD+` and four-eyes check.
- `GET /api/v1/lab/scenarios`, `POST /api/v1/lab/scenarios/{id}/{inject,reset}`

### Maintenance, Tickets, Knowledge, Reports, Audit, Search
- `GET|POST /api/v1/maintenance-windows`, `POST /api/v1/maintenance-windows/{id}/cancel`
- `GET|POST /api/v1/tickets`, `GET|PATCH /api/v1/tickets/{id}`, `POST /api/v1/tickets/{id}/notes`
- `GET|POST /api/v1/knowledge`, `GET|PATCH /api/v1/knowledge/{id}`
- `GET /api/v1/reports/{incident-summary,recovery-summary,customer-health,availability,slo,noisy-alerts}`
- `GET /api/v1/audit`, `GET /api/v1/audit/verify` (`ADMIN` only SHA-256 hash chain verification)
- `GET /api/v1/notifications`, `POST /api/v1/notifications/{id}/read`
- `GET /api/v1/search?q=`
