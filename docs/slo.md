# Service Level Objectives (SLOs) and SLAs

## SLO Definitions

Each service has an SLO row in `service_slo` (seeded by `V2__grants_and_seed.sql`):
- **Target availability**: `99.5%` (monthly error budget = `0.5%`) for `nw-storefront`, `nw-orders-api`, `nw-orders-db`, `gx-gateway`, and `gx-tracking-api`.
- **Multi-window burn-rate alerts** ([deploy/prometheus/rules/slo-burn-rate.yml](file:///d:/Programming/InfraCare/deploy/prometheus/rules/slo-burn-rate.yml)):
  - `ServiceErrorBudgetFastBurn` (`CRITICAL`): `5m` and `1h` failure ratios > `14.4x * 0.005` (`0.072`), guarded by minimum sample count (`>= 60` over 1h) and `for: 2m`.
  - `ServiceErrorBudgetSlowBurn` (`HIGH`): `30m` and `6h` failure ratios > `6x * 0.005` (`0.030`), guarded by minimum sample count (`>= 120` over 6h) and `for: 5m`.

## SLA Policies (`sla_policy`)

| Priority | Acknowledge Target | Resolve Target |
|---|---|---|
| `P1` | `15 min` | `240 min` |
| `P2` | `30 min` | `480 min` |
| `P3` | `120 min` | `1440 min` |
| `P4` | `480 min` | `2880 min` |

SLA breach states (`ON_TRACK`, `AT_RISK`, `BREACHED`, `MET`) are evaluated dynamically by `SlaCalculator` from `detectedAt` / `acknowledgedAt` / `resolvedAt` and surfaced on `/incidents`, `/incidents/:id`, `/overview`, and `/reports`.
