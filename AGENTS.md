# AGENTS.md - guidance for AI coding assistants

This file is for future Claude/AI sessions working on the
`jahia-community-centralcsp` module. Read this before changing anything.

## Project topology

- **Java backend** (`src/main/java/org/jahia/community/centralcsp/`)
  - `client/` - OkHttp-based CentralCSP API client + DTOs
  - `service/` - `CentralCspSettingsService` (JCR read/write, system session)
  - `digest/` - `CentralCspDigestJob` (Quartz `BackgroundJob`) and
    `CentralCspDigestScheduler` (OSGi `@Component` that owns per-site
    triggers)
  - `notification/` - `SsrfGuard`, `DigestPayload`, and `channel/` (Email,
    Webhook, Slack channel implementations)
  - `graphql/` - DXM GraphQL extensions (query + mutation)
- **JCR / CND** under `src/main/resources/META-INF/`
  (`definitions.cnd`, `spring/centralcsp-scheduler.xml`)
- **React frontend** under `src/javascript/CentralCsp/`
  (Moonstone components, registered via `@jahia/ui-extender`,
  exposed as a Module Federation remote - see `jahia.remotes` in
  `package.json`)
- **Cypress tests** under `tests/cypress/` driven by `tests/package.json`.
  Test stack uses Docker Compose with Mailpit (email assertions) and
  WireMock (mocked CentralCSP API) as sidecars.

Authoritative documents already in the repo:

- `SPEC.md` - the implementation spec (v2). This is the source of truth.
  Do not change behavior without updating it.
- `SECURITY-REVIEW.md` - full threat model and accepted mitigations.
- `SECURITY-FIXES.md` - the fixes already applied in response to the
  review. Do not regress any of them.
- `ACCESSIBILITY.md` - WCAG 2.1 AA checklist and screen-reader contract
  for the UI.
- `BUILD-REPORT.md` - most recent build/scan summary.

## Critical constraints

1. **Quartz 1.8.6, not 2.x.** Jahia provides Quartz 1.8.6 as a `provided`
   dependency. The OSGi `Import-Package` is pinned to
   `org.quartz;version="[1.8,3)"` (see `pom.xml`). Do **not** bump Quartz,
   and do not write code that depends on Quartz 2.x APIs (`JobBuilder`,
   `TriggerBuilder`, etc.). Use the 1.8 API style already in
   `CentralCspDigestScheduler`.
2. **Do not add new Maven or npm dependencies** without an explicit user
   request. The dependency set was deliberately minimized and reviewed.
3. **Do not downgrade security controls.**
   - The SSRF guard in `notification/SsrfGuard.java` blocks every reserved
     IP range listed in `SECURITY-FIXES.md` SEC-005/SEC-007. The dev-only
     allowlist (`testHostsAllowlist` + `testWebhookPort`) is gated on
     **both** the property being set **and** the request origin matching
     it; never relax that gate.
   - Webhook HMAC is computed over a single `byte[]` (`<ts>.<rawBody>`).
     Never reintroduce String round-trips on the signed payload.
   - Secrets (API key, webhook secret, Slack URL) are never returned by
     GraphQL. Only `hasX` + last-4 masks are exposed.
4. **Test scaffolding edits are scoped to `tests/`.** Build steps invoked
   from `ci.build.sh`, fixtures, and Cypress code may be modified to
   stabilize tests, but production code under `src/main/` must not change
   just to make a test pass - fix the test, or escalate.
5. **UI changes require accessibility-lead review.** Any modification to
   React components, ARIA wiring, focus management, copy that appears in
   the UI, or labels in `locales/{en,fr}.json` must be reviewed against
   `ACCESSIBILITY.md` and signed off by the accessibility lead before
   landing.

## How to run tests

From `tests/`:

- `yarn run e2e:ci` - headless Cypress run. Prints terminal logs from the
  browser via `cypress-terminal-report`. This is the right command for
  CI-like reproduction and when you want logs.
- `yarn run e2e:debug` - opens the Cypress GUI. Useful for stepping through
  a flaky spec, but it does **not** print terminal logs in the same way.

The full integration stack (`tests/docker-compose.yml`) brings up Jahia +
Mailpit + WireMock. `ci.build.sh` / `ci.startup.sh` orchestrate the build
and provisioning before Cypress runs.

## Cypress gotchas (already encountered)

- **`cy.apollo` defaults to root Basic Auth.** When asserting permissions
  for non-root users, use `cy.apolloClient({username, password})` and pass
  that client into the GraphQL call. The default client will always succeed
  as root and mask the bug.
- **`cy.its(path)` retries on null.** It will hang until timeout when the
  field is legitimately null. Use `.then(obj => obj?.path)` instead when
  `null` is a valid value (for example, `lastDigestRunAt` before the first
  run).
- **WireMock 3.x request log reset.** Use `DELETE /__admin/requests`. The
  older `POST /__admin/requests/reset` endpoint is gone in 3.x. WireMock
  listens on port **18080** in this test stack (not the default 8080).
  Stub mappings are still managed via `/__admin/mappings`.

## Where settings and secrets persist

- JCR path: `/sites/{siteKey}/centralcsp`
- Node type: `jnt:centralCspSettings` (defined in
  `src/main/resources/META-INF/definitions.cnd`)
- Secret-grade properties (`apiKey`, `webhookSecret`, `slackWebhookUrl`)
  are plain JCR strings, ACL-protected by the `siteAdminCentralCsp`
  permission, and tagged at the CND level so they are never returned by
  GraphQL (mutations accept them write-only; queries expose only
  `hasX` and last-4 masks).
- The digest cursor (`lastCursor`) and operational telemetry
  (`lastDigestRunAt`, `lastDigestStatus`, `lastDigestError`,
  `channelStatuses`) live on the same node and are written from
  `CentralCspDigestJob` via a system session.

## Working style

- Treat `SPEC.md` as authoritative. If a request conflicts with the spec,
  surface the conflict rather than silently diverging.
- Prefer small, reviewable edits. Do not refactor unrelated code while
  fixing a bug.
- After any change to a tracked file, commit immediately (per the user's
  global `CLAUDE.md` git workflow). Stage only the files you touched.
