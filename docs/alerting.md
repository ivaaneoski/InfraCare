# Alerting, Pipeline Watchdog, and SLOs

## Prometheus Scrape Jobs ([deploy/prometheus/prometheus.yml](file:///d:/Programming/InfraCare/deploy/prometheus/prometheus.yml))

- `blackbox-http` (`15s`): HTTP `/actuator/health` and `/healthz` probes for `nw-storefront`, `nw-orders-api`, `gx-gateway`, `gx-tracking-api`.
- `blackbox-tcp` (`15s`): TCP `5432` probe for `nw-orders-db`.
- `demo-apps` (`15s`): Micrometer JVM/HTTP metrics on `nw-orders-api` and `gx-tracking-api`.
- `node`: host Linux VM stats via `node-exporter:9100`.
- `infracare-api` (`api:8081`), `infracare-worker` (`worker:8082`), `prometheus`, `alertmanager`, `grafana`.

## Alert Rules ([deploy/prometheus/rules/](file:///d:/Programming/InfraCare/deploy/prometheus/rules/infracare.yml))

- `ServiceEndpointDown` (`CRITICAL`, `1m`), `TcpEndpointDown` (`HIGH`, `1m`), `ScrapeTargetDown` (`HIGH`, `1m`)
- `ServiceHighCpu` (`MEDIUM`, `2m`), `HostHighMemory` (`HIGH`, `5m`), `HostDiskAlmostFull` (`HIGH`, `10m`, excludes `tmpfs|overlay|9p` & `/mnt/.*` Windows host mounts)
- `ServiceErrorBudgetFastBurn` & `ServiceErrorBudgetSlowBurn` ([slo-burn-rate.yml](file:///d:/Programming/InfraCare/deploy/prometheus/rules/slo-burn-rate.yml)) with minimum sample guards (`count_over_time >= 60 / 120`) to avoid false triggers on cold startup.
- `Watchdog`: always-firing heartbeat routed to `POST /api/v1/webhooks/alertmanager`.

## Alertmanager Routing & Deduplication ([deploy/alertmanager/alertmanager.yml](file:///d:/Programming/InfraCare/deploy/alertmanager/alertmanager.yml))

Alertmanager delivers v4 webhooks with HTTP Basic Auth (`group_wait: 10s`, `repeat_interval: 5m`). InfraCare API validates `version == "4"`, deduplicates identical `(fingerprint, status, startsAt, endsAt)`, maps `(customer, service)` labels strictly against inventory, suppresses notifications during active maintenance windows (`SUPPRESSED`), reopens resolved incidents if identical alert returns within reopen window, and correlates upstream dependency outages (`CAUSED_BY_UPSTREAM`).
