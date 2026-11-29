# ADR-0001: Technology Stack and Pinned Versions

- **Status:** Accepted
- **Date:** 2026-11-29

## Context

InfraCare requires a Java 21 LTS + Spring Boot backend, a React/TypeScript frontend, PostgreSQL persistence with Flyway migrations, deterministic YAML runbook parsing, `docker-java` container control in a separate restricted worker, Testcontainers integration tests, and ArchUnit architectural enforcement.

At implementation time, Spring Boot `4.2.0` is the latest GA release on `start.spring.io` and Maven Central. Spring Boot 4 introduces modular starters (`spring-boot-starter-webmvc`, `spring-boot-starter-data-jpa`, `spring-boot-starter-flyway`, `spring-boot-starter-security`, `spring-boot-starter-restclient`) and manages Spring Security `7.2.0`, Flyway `12.11.0`, Jackson `3.1.8`, and Testcontainers `2.0.5`.

## Decision

1. Adopt **Java 21 LTS** (Eclipse Temurin `21.0.13.1+2`) and **Spring Boot `4.2.0`** as the parent POM.
2. Pin `springdoc-openapi-starter-webmvc-ui` to `3.2.1`, `archunit-junit5` to `1.5.1`, `docker-java` to `3.7.1`, `logstash-logback-encoder` to `9.0`, `spotless-maven-plugin` to `3.12.0`, and `jacoco-maven-plugin` to `0.8.16`.
3. Keep `libs/contracts` free of Spring Web and JPA dependencies (plain Java + SnakeYAML `2.7` / Jackson annotations only where needed, verified by ArchUnit).
4. Pin all container images to explicit release tags rather than `latest` (recorded in `docs/versions.md`).

## Consequences

- Spring Boot 4.x uses modular test starters (`spring-boot-starter-webmvc-test`, `spring-boot-starter-security-test`, `spring-boot-starter-data-jpa-test`) and Testcontainers 2.x (`org.testcontainers.postgresql.PostgreSQLContainer`).
- All modules build consistently via the committed Maven Wrapper (`mvnw` / `mvnw.cmd`).
- Compatibility is verified immediately in M0 via `mvnw.cmd verify` and re-verified in M2/M6 with Testcontainers and ArchUnit.
