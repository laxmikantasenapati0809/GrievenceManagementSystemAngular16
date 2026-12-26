# CivicFlow 2.0

See the [project README](README.md) for local setup and the citizen, officer and administrator walkthrough. The [QA plan](docs/qa.md) covers manual verification, browser tests, HTTP testing and SQL checks.

## Remaining scope

Officers share queues by exact service area. Individual assignment, escalation deadlines, attachments, a full audit trail and read receipts remain outside this version. The HTTP tests run against H2 and an isolated PostgreSQL service in CI. Production deployment still requires independent verification.
