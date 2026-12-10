# Local setup
Requirements: Java 17+, Maven, Node 18.19+ (Node 18 for Angular 16 compatibility).
Terminal 1 (PowerShell):
```powershell
cd backend
$env:GMS_ADMIN_PASSWORD = Read-Host "Choose an admin password (at least 8 characters)"
mvn spring-boot:run
```
Terminal 2, repository root:
```powershell
npm ci
npm start
```
Open http://localhost:4200. Register a user, log in, submit a complaint. Log out, log in as admin with username admin and the password chosen at first backend startup. Add a management officer with a matching role. Log out and log in through Management Team; resolve the complaint. User can then see the updated status.
H2 data persists in backend/data. Admin password is seeded only if admin does not exist. Do not commit database or credentials. Local HTTP only; production requires HTTPS, secure cookies, deployment proxy, dependency upgrades, security review and backups.
Validation: run npm run build and cd backend; mvn test. This implementation has not been executed in the authoring environment.
