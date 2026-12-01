# Pinned Versions

All versions below were verified at project bootstrap (2026-11-29). No `latest`, milestone, RC, or SNAPSHOT builds are used.

## Runtimes & Build Tools

| Component | Pinned Version | Notes |
|---|---|---|
| Java | `21.0.13.1+2` (local) / `eclipse-temurin:21-jdk-noble` (build) & `21-jre-alpine` (runtime) | Multi-arch (`amd64`/`arm64`) LTS |
| Maven (via Wrapper) | `3.9.11` | `mvnw.cmd` / `mvnw` |
| Node.js | `22-alpine3.24` (container) / `20.14.0+` (local) | LTS runtime for frontend build |

## Backend Libraries (Maven)

| Dependency / Plugin | Pinned Version | Source |
|---|---|---|
| Spring Boot | `4.2.0` | `spring-boot-starter-parent` (GA) |
| Spring Security | `7.2.0` | Managed by Spring Boot 4.2.0 |
| Flyway | `12.11.0` | Managed by Spring Boot 4.2.0 |
| Hibernate | `7.4.15.Final` | Managed by Spring Boot 4.2.0 |
| Jackson BOM | `3.1.8` | Managed by Spring Boot 4.2.0 |
| Testcontainers | `2.0.5` | Managed by Spring Boot 4.2.0 |
| `springdoc-openapi-starter-webmvc-ui` | `3.2.1` | Maven Central |
| `archunit-junit5` | `1.5.1` | Maven Central |
| `docker-java-core` / `docker-java-transport-httpclient5` | `3.7.1` | Maven Central (worker module only) |
| `logstash-logback-encoder` | `9.0` | Maven Central |
| `snakeyaml` | `2.7` | Managed / Maven Central |
| `spotless-maven-plugin` | `3.12.0` | Maven Central |
| `jacoco-maven-plugin` | `0.8.16` | Maven Central |

## Container Images

| Service | Pinned Image Tag |
|---|---|
| PostgreSQL (App & Demo) | `postgres:17.12-alpine` |
| Java Build Stage | `eclipse-temurin:21.0.13.1_2-jdk-noble` |
| Java Runtime Stage | `eclipse-temurin:21.0.13.1_2-jre-noble` |
| Frontend Build Stage | `node:22-alpine3.24` |
| Nginx (Web & Demo Targets) | `nginx:1.30.8-alpine` |
| Prometheus | `prom/prometheus:v3.16.0` |
| Alertmanager | `prom/alertmanager:v0.35.1` |
| Blackbox Exporter | `prom/blackbox-exporter:v0.29.1` |
| Node Exporter | `prom/node-exporter:v1.13.1` |
| Grafana | `grafana/grafana:12.4.16` |
| Mailpit | `axllent/mailpit:v1.34.0` |
| Docker Socket Proxy | `tecnativa/docker-socket-proxy:0.3.0` |
| Caddy (Cloud overlay) | `caddy:2.11.9-alpine` |
