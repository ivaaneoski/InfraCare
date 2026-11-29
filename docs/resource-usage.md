# Resource Usage Report

Measured via `docker stats --no-stream` on the full Compose profile (`16` running healthy containers) in WSL2 Docker Engine `29.1.3` on Windows 11 (`15.7 GB` host RAM), after full implementation build (`2026-11-29`).

| Container | Actual Memory Usage | Configured Limit | Memory % | CPU % |
|---|---|---|---|---|
| `infracare-api` | `355.5 MiB` | `512 MiB` | `69.43%` | `3.06%` |
| `infracare-nw-orders-api` | `222.7 MiB` | `256 MiB` | `86.98%` | `0.23%` |
| `infracare-worker` | `187.8 MiB` | `256 MiB` | `73.37%` | `0.94%` |
| `infracare-grafana` | `173.1 MiB` | `256 MiB` | `67.62%` | `1.08%` |
| `infracare-gx-tracking-api` | `142.3 MiB` | `256 MiB` | `55.59%` | `3.61%` |
| `infracare-prometheus` | `66.71 MiB` | `384 MiB` | `17.37%` | `1.09%` |
| `infracare-db-app` | `63.97 MiB` | `256 MiB` | `24.99%` | `0.41%` |
| `infracare-nw-orders-db` | `57.79 MiB` | `128 MiB` | `45.15%` | `0.00%` |
| `infracare-mailpit` | `27.15 MiB` | `64 MiB` | `42.43%` | `3.26%` |
| `infracare-alertmanager` | `23.78 MiB` | `64 MiB` | `37.16%` | `0.28%` |
| `infracare-blackbox` | `19.59 MiB` | `32 MiB` | `61.21%` | `0.00%` |
| `infracare-node-exporter` | `14.11 MiB` | `32 MiB` | `44.10%` | `0.00%` |
| `infracare-web` | `7.242 MiB` | `32 MiB` | `22.63%` | `0.00%` |
| `infracare-nw-storefront` | `6.27 MiB` | `16 MiB` | `39.18%` | `0.00%` |
| `infracare-socket-proxy` | `5.93 MiB` | `32 MiB` | `18.53%` | `0.12%` |
| `infracare-gx-gateway` | `5.875 MiB` | `16 MiB` | `36.72%` | `0.00%` |
| **Total (observed)** | **~1,379.7 MiB (~1.35 GiB)** | **~2.32 GiB** | — | — |
