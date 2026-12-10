# CivicFlow 2.0

## Local development
Use Node 22.22.3 or a compatible newer version, Java 17+ and Maven.
In PowerShell:
```powershell
cd backend
$env:GMS_ADMIN_PASSWORD = Read-Host "Choose an admin password (8+ characters)"
mvn spring-boot:run
```
In another terminal at repository root:
```powershell
npm ci
npm start
```
Open http://localhost:4200. The initial administrator username is admin. The bootstrap password only applies to a new administrator account.

Create an officer with a service area, register a citizen, and submit a grievance using the same service area. The officer can progress and resolve it; the citizen can close or reopen it. Activity is persisted in H2.

## Verification
Run npm run build and, in backend, mvn verify. GitHub Actions runs both on enhancement/gms-2.0 pushes.
The integration test exercises controller/service behavior with a real database; it is not a browser or HTTP security-filter test.

## Remaining scope
Individual officer assignment, SLA escalation, secure attachments, full audit trail, read/unread notifications, PostgreSQL/Flyway migration, layered backend refactor, browser automation and production deployment hardening remain outstanding. Do not treat this development branch as production-ready.
