# CivicFlow test plan

A citizen needs to know whether an issue is still open. The service team needs an accurate queue, and both parties need a timeline that agrees with the final status.

## Test environment

Use a fresh local database, fictional names and synthetic phone numbers. By default the Java tests start Spring Boot with isolated in-memory H2 databases. GitHub Actions also reruns the HTTP suite against a disposable PostgreSQL 16 service on the runner. They do not require a hosted database. Browser tests serve the compiled Angular files from the same origin as the API.

For a manual run, create a citizen and an officer for the department `Roads`. Use separate browser profiles to keep the sessions independent. Record the commit, browser, test ID and actual result for each run. The table defines expectations. The [workflow](../.github/workflows/civicflow-ci.yml) records automated results.

## Regression scenarios

| ID and scenario | Test data | Test case | Steps | Expected result |
| --- | --- | --- | --- | --- |
| CF-01 · Status counts | One ticket in each of the four statuses | Compare counts to filtered rows | 1. Clear the search. 2. Select each status card. 3. Compare the dropdown and table. 4. Select All grievances. | Each status shows one matching row. All grievances shows four. |
| CF-02 · Search and status | One in-progress ticket contains “Market Road” | Combine filters | 1. Search for `MARKET`. 2. Select Pending. 3. Select In progress. 4. Export CSV. | Pending shows zero. In progress shows one. The CSV contains only the matching row. |
| CF-03 · Deletion | One pending ticket | Delete a ticket while editing it | 1. Open Details. 2. Enter a draft note. 3. Choose Edit. 4. Choose Delete and confirm. 5. Refresh. | The row, details, note and edit draft disappear. The ticket stays deleted after refresh. |
| CF-04 · Cancel deletion | One pending ticket | Keep user input when deletion is cancelled | 1. Open Details. 2. Type a note. 3. Choose Delete and cancel. | The ticket, open details and note remain. No delete request is sent. |
| CF-05 · Reopen and close | Citizen and officer in Roads | Trace a complaint through both roles | 1. Submit. 2. Start work and resolve. 3. Reopen as citizen. 4. Resolve again. 5. Accept and close. | The final state is Closed. The timeline has six entries, including submission, in the same order as the database. |
| CF-06 · Competing updates | Simulated HTTP 409 during a transition | Recover without losing the note | 1. Run the conflict test in the Angular suite. 2. Inspect the refreshed ticket and note. | The user sees a status conflict, retains the draft, and can review the latest status. The client sends the update only once. |
| CF-07 · Registration | Two identical usernames and a blank username | Reject invalid accounts | 1. Register a citizen. 2. Repeat the registration. 3. Submit a blank username through the API. | The first request succeeds. A duplicate returns 409 and the UI describes the username conflict. A blank username returns 400. |
| CF-08 · Session boundary | Two separate test accounts | Check sign-out cleanup | 1. Set a filter and start a feedback draft. 2. Sign out. 3. Sign in to the other account. | The old filters and draft are cleared. The previous session cannot return a user profile. |

## Evidence and limits

| Suite | What it checks |
| --- | --- |
| [Angular regression tests](../src/app/civicflow.component.spec.ts) | Filter and search logic, deletion, simulated conflicts, account creation messages and sign-out cleanup. Uses controlled responses for cancellation, rejection and conflicts. |
| [Selenium browser tests](../backend/src/test/java/com/gms/CivicflowBrowserTest.java) | CF-01, search in CF-02 and the real deletion flow in CF-03. Uses explicit waits, Chrome screenshots and a SQL check for deletion. |
| [REST Assured tests](../backend/src/test/java/com/gms/GrievanceApiTest.java) | CF-05, CF-07 and CF-08. Exercises HTTP sessions, checks status codes and compares the timeline with stored actors. |
| [Controller workflow](../backend/src/test/java/com/gms/CivicflowWorkflowTest.java) and [MockMvc tests](../backend/src/test/java/com/gms/ApplicationTest.java) | Check the allowed roles and the unauthenticated response for complaints and session lookups. |

CSV contents and real simultaneous edits still need manual verification. The conflict simulation verifies client recovery. A hosted database and other browsers require separate checks.

## Reconcile an activity timeline

Run this read-only query against a local test database. Bind `?` to the numeric part of the tracking ID. Compare each actor and message with the timeline, then check the final complaint status.

```sql
SELECT c.id, c.status, a.actor, a.message, a.created_at
FROM complaints c
JOIN grievance_activity a ON a.complaint_id = c.id
WHERE c.id = ?
ORDER BY a.id;
```

For a failed case, record the steps, expected and actual results, relevant response status and a screenshot with only test data. Link the issue to its regression test and rerun the failed case after the fix.

## Department routing and log visibility

| Scenario | Test data | Test case | Steps | Expected result |
| --- | --- | --- | --- | --- |
| CF-09 | One Water supply officer and one Sanitation officer | Check queues for identical issue types | Submit a Repair to each department. Sign in as each officer. Check Overview, Analytics, Updates and the filtered export. | Only the current department's tickets appear. The admin sees both. |
| CF-10 | Two officers assigned to Roads | Check a shared queue | Create a Roads ticket. Resolve as the first officer. Refresh as the second. | Both officers see the same status. The log names the officer who resolved it. |
| CF-11 | One officer, a citizen and an admin | Verify log visibility | Open a case, add a comment, resolve, then sign out. Check Officer log as the admin and verify the other users have no link. | Only the admin can retrieve the log. The citizen sees the case history without internal read or sign-in events. |
| CF-12 | Admin with over 100 logged events | Review older events | Load older entries and search by officer or case. | Entries are ordered newest first without duplicates. Search covers the loaded pages. |

The browser test captures the Water supply queue and the administrator log. The REST suite checks independent sessions, departmental filtering and log access on both databases. The shared-queue, export and pagination scenarios include manual checks.
