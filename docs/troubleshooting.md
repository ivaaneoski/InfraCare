# Troubleshooting Guide

## Windows 11 + WSL2 Docker Issues

1. **Docker containers stop when no WSL terminal is open**:
   WSL2 automatically shuts down an idle Linux distro shortly after the last Windows `wsl.exe` client exits (which stops systemd/dockerd). Keep a `wsl -d Ubuntu` session open while running sustained demos, or configure `[wsl2]` / `vmIdleTimeout=-1` in `%UserProfile%\.wslconfig`.
2. **`HostDiskAlmostFull` firing on `/mnt/c` (`9p`)**:
   Already filtered out in [deploy/prometheus/rules/infracare.yml](file:///d:/Programming/InfraCare/deploy/prometheus/rules/infracare.yml) via `fstype!~"tmpfs|overlay|9p",mountpoint!~"/usr/src.*|/mnt/.*"`.
3. **PowerShell JSON quoting across `wsl docker exec`**:
   [demo/fault-injection/inject.ps1](file:///d:/Programming/InfraCare/demo/fault-injection/inject.ps1) pipes JSON payloads via `--data-binary "@-"` into `docker exec -i` so Windows PowerShell never strips quotes.
4. **Java version mismatch when running Maven**:
   Set `JAVA_HOME` to Temurin JDK 21 (e.g., `C:\Users\ivaan\.jdks\jdk-21.0.13.1+2`) before running `.\mvnw.cmd`.

## Alerting & Recovery Troubleshooting

- **Pipeline Watchdog Degraded**: Check `GET /api/v1/system/pipeline-status`, Prometheus `/api/v1/alerts`, and Alertmanager basic-auth credentials in `deploy/alertmanager/secrets/webhook_password`.
- **Four-Eyes Approval Blocked (`403 FOUR_EYES_VIOLATION`)**: Approval must be submitted by a different user with role `LEAD` or `ADMIN`.
- **Recovery Rejected by Worker**: Confirm `action_id` exists in `deploy/recovery-actions.yml`, `approval_expires_at` has not elapsed, and the target Docker container carries label `infracare.lab=true`.
