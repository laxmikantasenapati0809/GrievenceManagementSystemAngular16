# CivicFlow · Grievance management

CivicFlow gives residents a tracking number for a service issue and lets them decide whether the reported fix actually solved it. Officers work from a queue for their department. Administrators manage officers, view grievances across departments and review feedback.

[Manual test plan](docs/qa.md) · [Browser tests](backend/src/test/java/com/gms/CivicflowBrowserTest.java) · [API and SQL checks](backend/src/test/java/com/gms/GrievanceApiTest.java) · [GitHub Actions](https://github.com/laxmikantasenapati0809/GrievenceManagementSystemAngular16/actions?query=workflow%3A%22CivicFlow+verification%22)

## Follow one case

An example citizen reports a broken streetlight on Market Road. An officer records what was fixed. If the light is still out, the citizen can reopen the same case without losing the conversation.

```mermaid
stateDiagram-v2
    [*] --> Pending : Submit
    Pending --> InProgress : Start work
    Pending --> Resolved : Resolve directly
    InProgress --> Resolved : Resolve
    Resolved --> Pending : Reopen
    Resolved --> Closed : Accept fix
    Closed --> [*]
    state "In progress" as InProgress
```

- **Citizen** — Submit, edit or delete pending grievances. Add comments, reopen or close a resolved case and leave feedback.
- **Officer** — View grievances for an assigned department, record progress and explain the resolution.
- **Administrator** — Create officers, review all grievances and inspect activity and feedback.

Search by tracking ID, description or department. The dashboard counts follow the search. Selecting a status filters the visible rows and CSV export.

## Run locally

Use Node.js 22.22.3, Java 17 and Maven 3.9, or compatible versions. The commands below assume PowerShell and a checkout of this branch. Use fictional data for the demo.

**1. Start Spring Boot** from the repository root. Choose a local administrator password of at least eight characters when prompted. It is only used to create the first admin account.

```powershell
Set-Location backend
$env:GMS_ADMIN_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'Local admin password' -AsSecureString)).Password
mvn spring-boot:run
```

**2. Start Angular** from the repository root in a second terminal.

```powershell
npm ci
npm start
```

**3. Open [localhost:4200](http://localhost:4200).** Sign in as `admin`, create an officer for `Roads` and sign out. Register a citizen and submit a case with the exact same department. Sign in as the officer to resolve it. Return as the citizen to accept or reopen it.

The Angular dev server proxies `/api` to port 9090. Local H2 data persists under `backend/data`. The [runtime configuration](backend/src/main/resources/application.properties) also supports PostgreSQL through `JDBC_DATABASE_URL`, `DB_USER` and `DB_PASSWORD`. Keep credentials outside the repository.

## Departments and the officer log

An admin can add several officers to one department, or type a new department name under Officers. Citizens select a department separately from the issue type. Existing accounts use their role_type as their department. Review old department names before rollout because the queue now matches department_type, independent of management_type.

Only an administrator can read the Officer log. It stores sign-ins, explicit sign-outs, password changes, queue and update reads, detail reads, comments and state changes separately from the public case history. Page visits and CSV exports are marked UI and reported by the client. Background refreshes can also create read entries. The log omits password values, comment text, typing, local filter changes and failed attempts. It retains records after a case is deleted. Load earlier pages in batches of 100. Search covers loaded entries.

## Run the tests

Install Chrome for the browser suites. Run from the repository root after `npm ci`.

```powershell
npm run build
npm run test:civicflow
Set-Location backend
mvn -B "-Dcivicflow.e2e=true" verify
```

| Layer | Tools | Example |
| --- | --- | --- |
| Frontend | Angular 22, TypeScript, Jasmine, Karma | A status conflict refreshes the ticket and preserves an unsent note. |
| HTTP API | Spring Boot, JUnit 5, REST Assured | An officer resolves the case twice with a citizen reopening it in between. |
| Persistence | JDBC, SQL, H2, PostgreSQL | The saved status and ordered actors match the six expected events. |
| Browser | Selenium WebDriver, headless Chrome | A citizen deletes a ticket while its details and edit form are both open. |

The browser tests use the production build in `dist/gms` and start a test server on a random port. They need no running development server. From `backend`, run `mvn verify` for Java checks without the browser suite.

The [verification workflow](.github/workflows/civicflow-ci.yml) builds the frontend and runs the suites. A dependency job reports npm advisories and checks runtime packages for high or critical findings. A database job repeats the REST Assured tests on an isolated PostgreSQL 16 service and saves the results in `civicflow-postgres-results`. The `civicflow-test-results` artifact retains Java test reports and browser screenshots for seven days. Locally, see `backend/target/surefire-reports` and `backend/target/screenshots`.

## Project structure

- [Angular entry point](src/main.ts) starts the standalone [CivicFlow component](src/app/civicflow.component.ts). The older module and dashboards remain in the repository for reference.
- [HTTP client](src/app/portal-api.ts) handles requests, session tokens and context-specific errors.
- [Spring controller](backend/src/main/java/com/gms/Api.java) handles sessions, role checks and grievance transitions. [Schema](backend/src/main/resources/schema.sql) defines the tables.
- [QA plan](docs/qa.md) maps manual scenarios to automated coverage and explains what remains to be tested.

This is a demonstration project. Department names use exact matching. The automated suite covers H2, PostgreSQL 16 and Chrome. Validate production database behaviour, operational controls and deployment settings before handling real citizen data.

## Assignment and service deadlines

Admins can mark senior officers under **Officers**, reassign active cases in **Details**, and review exceptions under **Performance**. Officers see their department queue. Once assigned, only the owner and admins can post staff updates. Citizens retain their own feedback and reopening actions.

New and reopened cases go to a regular officer with the fewest open cases in that department, with senior officers as backup. The scheduler retries unassigned cases and starts deadlines on existing open cases without timestamps. Changing departments or reassigning preserves the deadline. Reopening starts a new cycle.

- `civicflow.sla.hours` defaults to 48 elapsed hours. Overdue cases go to a department senior or directly to admin review when no senior is available.
- `civicflow.escalation.hours` defaults to 24 additional hours before admin review. The assigned officer can still resolve a case under admin review.
- `civicflow.sweep.ms` defaults to 60000. Escalation events appear in the timeline. Refresh the workspace for background changes. There is no email delivery.

Performance measures the latest cycle per case. Resolved and closed cases credit the resolving officer. Durations run from cycle start to resolution, including time before reassignment. Historical cases without timestamps and admin resolutions are excluded from officer resolution metrics.
