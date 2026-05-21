# CentralCSP Connector

`jahia-community-centralcsp` is a site-level Jahia 8.2 OSGi module that connects
a Jahia site to a [CentralCSP](https://api.centralcsp.com) application. Site
administrators configure an API key, pick a CentralCSP Application, and choose
a digest schedule with one or more notification channels. A scheduled
background job periodically pulls new CSP violations from CentralCSP and
dispatches a single canonical digest payload to every enabled channel. A
second tab in the same site-admin route lists recent violations on demand,
live-proxied through the module's GraphQL backend. The module is intended for
Jahia site administrators and developers who need to surface CSP violations
inside Jahia without standing up a separate notification pipeline.

## Features

- Three independently enableable notification channels sharing one digest
  payload:
  - **Email** — one or more RFC 5322 recipients, one mail per recipient.
  - **Webhook** — HTTPS POST with HMAC-SHA256 signed body.
  - **Slack** — Incoming Webhook using Block Kit.
- Recent CSP violations listing surfaced in the site-admin UI (live-proxied
  from CentralCSP via the module's GraphQL extension).
- Per-site digest scheduler backed by a Quartz `CronTrigger` (cron expression
  is per-site, validated against Quartz grammar).
- Per-site cursor (`lastCursor`) so each digest only contains new violations.
- Site-admin UI (React + Moonstone) with tabs for Settings and Violations,
  registered under the standard Jahia site admin route.
- API-key probe-on-save so administrators see immediately whether the key is
  accepted, unauthorized, or unreachable.
- Secrets (API key, webhook secret, Slack URL) are never returned by GraphQL —
  only `hasX` flags and last-4 masks are exposed.

## Requirements

- Jahia 8.2.x (parent POM `org.jahia.modules:jahia-modules:8.2.2.1`)
- Java 11
- Quartz 1.8.6 — provided by the Jahia platform (do not bundle Quartz 2.x; the
  OSGi `Import-Package` is pinned to `org.quartz;version="[1.8,3)"`)
- Node `v22.6.0` and Yarn `1.22.21` (classic) — installed automatically by the
  `frontend-maven-plugin` during the Maven build
- Jahia modules at runtime: `default`, `siteSettings`, `graphql-dxm-provider`

## Installation

1. Build the bundle:

   ```
   mvn clean install
   ```

   The output is `target/jahia-community-centralcsp-1.0.0-SNAPSHOT.jar`.

2. Deploy the JAR into Jahia. Either drop it into `digital-factory-data/modules/`
   on the Jahia server, or upload it through Server Administration → Modules.

3. In Site Administration, enable the **CentralCSP Connector** module for the
   target site. The site-admin route registers automatically once enabled.

4. Grant the `siteAdminCentralCsp` permission to the roles that should manage
   CentralCSP settings on the site.

## Configuration

### Site-admin UI

Open the **CentralCSP** entry in your site's administration menu. The
Settings tab exposes:

- **API key** — required; probed against CentralCSP on save. Stored as a
  write-only secret (never returned by GraphQL).
- **Workspace** and **Application** — picked from the live CentralCSP API
  using the saved key.
- **Digest schedule** — Quartz cron expression (default `0 0 8 * * ?` —
  daily 08:00 server time).
- **Email channel** — enable toggle plus a chip input for one or more
  recipients (RFC 5322).
- **Webhook channel** — enable toggle, HTTPS URL, and an HMAC-SHA256 shared
  secret (write-only).
- **Slack channel** — enable toggle and a `https://hooks.slack.com/services/...`
  Incoming Webhook URL (write-only).

The Violations tab lists recent violations for the configured application,
live-proxied through GraphQL.

All values persist under JCR at `/sites/{siteKey}/centralcsp` on a node of
type `jnt:centralCspSettings`. Secrets are stored as plain JCR string
properties protected by ACL and the `siteAdminCentralCsp` permission; they
are never returned over GraphQL (see `SECURITY-REVIEW.md` for the threat
model).

### System / OSGi properties

These are read by the backend at runtime. They are intentionally for tests
and development; in production they should be unset.

| Property | Purpose |
|---|---|
| `org.jahia.community.centralcsp.apiBaseUrl` | Override the CentralCSP base URL (default `https://api.centralcsp.com`). Used by tests pointing at a WireMock sidecar. |
| `org.jahia.community.centralcsp.testHostsAllowlist` | Comma-separated host:port allowlist that relaxes the SSRF guard. Dev/CI only. |
| `org.jahia.community.centralcsp.testWebhookPort` | Allows a webhook target on the listed port to use plain HTTP. Dev/CI only. |

## Development

Backend build (Maven invokes the frontend build via `frontend-maven-plugin`):

```
mvn clean install
```

End-to-end tests (Cypress, requires Docker for the test stack):

```
cd tests
yarn install
yarn e2e:ci
```

Useful frontend scripts at the repo root: `yarn build`, `yarn watch`,
`yarn lint`.

## Security

- All outbound HTTP from the digest dispatcher (CentralCSP API, webhook,
  Slack) is HTTPS-only and goes through an SSRF guard that blocks RFC 1918,
  loopback, link-local, ULA, multicast, IPv4-mapped IPv6, and other reserved
  ranges, with a single DNS resolution feeding both the guard and the
  connect step (no rebinding TOCTOU).
- Webhook bodies are signed with HMAC-SHA256 computed over `<timestamp>.<rawBody>`
  as a single `byte[]` to avoid encoding mismatches.
- The API key is probed against CentralCSP on save so administrators see
  `OK`, `UNAUTHORIZED`, or `UNREACHABLE` before leaving the form.
- Secrets are never returned by GraphQL — only `hasApiKey`, `apiKeyMasked`,
  `hasWebhookSecret`, `webhookUrlMask`, and `slackWebhookUrlMask` are
  exposed.

Full details: see `SECURITY-REVIEW.md` and `SECURITY-FIXES.md`.

## Accessibility

The site-admin UI targets WCAG 2.1 AA. See `ACCESSIBILITY.md` for the
detailed checklist, keyboard-flow coverage, and screen-reader announcements.
Any change to UI components must be reviewed by the accessibility lead
before it lands.

## License

The repository does not currently ship a top-level `LICENSE.txt` and the
Maven POM does not declare a `<licenses>` block. The frontend `package.json`
declares `MIT` and the Cypress workspace declares `SEE LICENSE IN LICENSE.txt`
(file not yet present). Treat the module as Jahia Community licensed until a
license file is committed; raise an issue if you need a definitive answer
before shipping.
