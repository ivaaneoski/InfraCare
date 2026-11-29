# InfraCare Demo Script

1. Ensure the full stack is healthy:
   ```powershell
   .\infracare.ps1 status
   ```
2. Run automated Scenario A (`nw-storefront` outage -> Alertmanager incident -> recovery request -> four-eyes approval -> worker restart -> verification):
   ```powershell
   .\infracare.ps1 demo
   ```
3. Verify UI, emails, and audit log:
   - Open Web UI (`http://127.0.0.1:8080`), sign in as `e.eng` or `e.lead`, inspect `/overview`, `/incidents`, `/board`, `/services`, `/reports`, `/lab`, and `/admin`.
   - Open Mailpit (`http://127.0.0.1:8025`) to inspect approval/recovery notification emails.
   - Open Audit Log (`/admin` or `GET /api/v1/audit/verify` as `admin`) to confirm hash-chain validity.
4. Exercise additional scenarios manually:
   - Scenario C (`cpu-burn`): `.\infracare.ps1 inject -Scenario C`
   - Scenario D (DB stop & dependency correlation): `.\infracare.ps1 inject -Scenario D`
   - Scenario F (`latency`): `.\infracare.ps1 inject -Scenario F`
   - Scenario G (`error-rate`): `.\infracare.ps1 inject -Scenario G`
   - Restore clean baseline: `.\infracare.ps1 reset`
