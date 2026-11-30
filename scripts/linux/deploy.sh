#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/../.."
docker compose -f docker-compose.yml -f docker-compose.cloud.yml --profile full pull
docker compose -f docker-compose.yml -f docker-compose.cloud.yml --profile full up -d --remove-orphans
docker compose -f docker-compose.yml -f docker-compose.cloud.yml --profile full ps
