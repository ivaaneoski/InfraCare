# Cloud Deployment Guide

InfraCare includes an optional production/VM deployment overlay (`docker-compose.cloud.yml`) fronted by Caddy with automated TLS (`deploy/caddy/Caddyfile`) and Linux helper scripts (`scripts/linux/bootstrap-vm.sh`, `scripts/linux/deploy.sh`), plus CI/CD workflows (`.github/workflows/deploy.yml`).

## Components

- [docker-compose.cloud.yml](file:///d:/Programming/InfraCare/docker-compose.cloud.yml): Adds Caddy TLS reverse proxy on ports `80`/`443` and binds observability UIs cleanly behind TLS/private networks.
- [deploy/caddy/Caddyfile](file:///d:/Programming/InfraCare/deploy/caddy/Caddyfile): Routes HTTPS traffic for `${INFRACARE_DOMAIN}` to `web:8080`.
- [scripts/linux/bootstrap-vm.sh](file:///d:/Programming/InfraCare/scripts/linux/bootstrap-vm.sh): Installs Docker Engine + UFW firewall rules on an Ubuntu VM.
- [scripts/linux/deploy.sh](file:///d:/Programming/InfraCare/scripts/linux/deploy.sh): Pulls latest release images, deploys `docker compose -f docker-compose.yml -f docker-compose.cloud.yml up -d`, and checks `/api/v1/ready`.
- [.github/workflows/deploy.yml](file:///d:/Programming/InfraCare/.github/workflows/deploy.yml): Manual `workflow_dispatch` GitHub Actions deployment workflow.

> Note: Cloud VM deployment was authored and checked syntactically, but not deployed to a remote cloud VM in this local environment.
