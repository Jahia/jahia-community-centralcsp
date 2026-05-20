# jahia-community-centralcsp — Implementation Spec

**Spec revision v2 (2026-05-20):** multi-recipient digests; API-key probe-on-save; three independently-enableable delivery channels (Email + Webhook + Slack) sharing one digest payload; secret-grade treatment for `webhookSecret` and `slackWebhookUrl`.

## 1. Overview & goals

`jahia-community-centralcsp` is a **site-level** Jahia 8.2 OSGi module that connects a Jahia site to a [CentralCSP](https://api.centralcsp.com) application. Site administrators configure an API key, pick the CentralCSP Application ID, and choose a digest schedule + notification channels. A scheduled background job periodically pulls new CSP violations from CentralCSP and dispatches a **single canonical digest payload** to every enabled channel: **Email** (one or more RFC 5322 recipients), **Webhook** (HTTPS POST with HMAC-SHA256 signature), and **Slack** (Incoming Webhook, Block Kit). All three channels are independently enableable per site and fed by the same digest job. A second tab in the same admin route lists recent violations on demand (live-proxied via GraphQL through the module's backend). Settings, secrets (API key, webhook secret, Slack URL), and the per-site digest cursor are persisted under `/sites/{siteKey}/centralcsp` in JCR.

The module mirrors `securitytxt` for shape (site-level admin route, JCR settings, GraphQL extensions, Cypress tests) and re-uses patterns from `customgpt-ai` (external HTTP API integration), `brute-force-login-protection` (`MailService` use and notification throttling), and `report-users-and-groups` (Quartz `BackgroundJob` wiring through `META-INF/spring`).

---

## 2. Module metadata

| Field | Value |
|---|---|
| **groupId** | `org.jahia.community` |
| **artifactId** | `jahia-community-centralcsp` |
| **version** | `1.0.0-SNAPSHOT` |
| **packaging** | `bundle` |
| **parent** | `org.jahia.modules:jahia-modules:8.2.2.1` (same as `securitytxt`) |
| **name** | `CentralCSP Connector` |
| **Bundle-Category** | `jahia-module` |
| **jahia-depends** | `default,siteSettings,graphql-dxm-provider` |
| **jahia-module-type** | (default — site module; do not set `system`) |
| **require-capability** | `osgi.extender;filter:="(osgi.extender=org.jahia.bundles.blueprint.extender.config)"` (Blueprint extender is required because we ship a Spring XML for the Quartz job, same as `report-users-and-groups`) |
| **node** | `v22.6.0`, **yarn** `v1.22.21` (classic) |
| **frontend-maven-plugin** | `1.15.0` |
| **maven-release-plugin** | `2.5.3` |
| **maven-bundle-plugin** | inherited from parent; `<_dsannotations>org.jahia.community.centralcsp.*</_dsannotations>` |

### Maven dependencies (compile)

| Dependency | Version | Scope | Notes |
|---|---|---|---|
| `com.graphql-java:graphql-java` | `${graphql-java.version}` | provided | inherited from parent |
| `com.graphql-java-kickstart:graphql-java-servlet` | `${graphql-java-servlet.version}` | provided | |
| `io.github.graphql-java:graphql-java-annotations` | `${graphql-java-annotations.version}` | provided | |
| `org.jahia.modules:graphql-dxm-provider` | `3.4.0` | provided | |
| `com.squareup.okhttp3:okhttp` | `4.12.0` | compile | **HTTP client of choice** — already used by `customgpt-ai`; lightweight, supports HTTPS by default. Justification: bundling `okhttp` keeps us consistent with `customgpt-ai` and avoids the JDK 11+ `HttpClient` cookie/keepalive friction observed inside OSGi classloaders. |
| `com.fasterxml.jackson.core:jackson-databind` | provided by Jahia platform | provided | JSON parsing of CentralCSP responses |
| `org.apache.commons:commons-lang3` | provided by Jahia platform | provided | |

### OSGi `<import-package>`

```
graphql.annotations.annotationTypes;version="[7.2,99)",
graphql.schema;version="[13.0,99)",
graphql;version="[13.0,99)",
org.jahia.modules.graphql.provider.dxm;version="[2.8,4)",
org.jahia.services.content;version="[8.0,99)",
org.jahia.services.mail;version="[8.0,99)",
org.jahia.services.scheduler;version="[8.0,99)",
org.quartz;version="[2.0,3)",
*
```

No `<export-package>` (module is internal).

---

## 3. Directory tree

```
centralcsp-connector/
├── pom.xml
├── package.json
├── yarn.lock
├── webpack.config.js
├── README.md
├── AGENTS.md
├── CLAUDE.md
├── LICENSE.txt
├── SECURITY.md
├── src/
│   ├── main/
│   │   ├── import/
│   │   │   ├── permissions.xml
│   │   │   └── repository.xml
│   │   ├── java/org/jahia/community/centralcsp/
│   │   │   ├── CentralCspConstants.java
│   │   │   ├── client/
│   │   │   │   ├── CentralCspClient.java
│   │   │   │   ├── CentralCspApiException.java
│   │   │   │   ├── dto/
│   │   │   │   │   ├── CspViolation.java
│   │   │   │   │   ├── CspViolationPage.java
│   │   │   │   │   ├── Workspace.java
│   │   │   │   │   └── Application.java
│   │   │   ├── service/
│   │   │   │   ├── CentralCspSettingsService.java
│   │   │   │   ├── CentralCspSettingsServiceImpl.java
│   │   │   │   └── model/SiteSettings.java
│   │   │   ├── digest/
│   │   │   │   ├── CentralCspDigestJob.java          (BackgroundJob)
│   │   │   │   ├── CentralCspDigestScheduler.java    (@Component — (re)schedules jobs per site)
│   │   │   │   └── DigestMailComposer.java
│   │   │   └── graphql/
│   │   │       ├── CentralCspGraphQLExtensionsProvider.java
│   │   │       ├── CentralCspQueryExtension.java
│   │   │       ├── CentralCspMutationExtension.java
│   │   │       ├── GqlCentralCspSettings.java
│   │   │       ├── GqlCentralCspViolation.java
│   │   │       ├── GqlCentralCspViolationPage.java
│   │   │       ├── GqlCentralCspWorkspace.java
│   │   │       └── GqlCentralCspApplication.java
│   │   └── resources/
│   │       ├── META-INF/
│   │       │   ├── definitions.cnd
│   │       │   └── spring/
│   │       │       └── centralcsp-scheduler.xml   (optional fallback Quartz trigger; primary scheduling is per-site dynamic — see §8)
│   │       └── resources/
│   │           ├── centralcsp.properties           (en, default)
│   │           ├── centralcsp_fr.properties
│   │           └── email-templates/
│   │               ├── digest.html.template
│   │               └── digest.text.template
│   └── javascript/
│       ├── index.js
│       ├── init.js
│       └── CentralCsp/
│           ├── register.jsx
│           ├── CentralCspRoute.jsx              (top-level: handles tabs)
│           ├── CentralCspSettings.jsx
│           ├── CentralCspSettings.scss
│           ├── CentralCspViolations.jsx
│           ├── CentralCspViolations.scss
│           ├── CentralCsp.gql.js
│           └── components/
│               ├── ApplicationPicker.jsx
│               └── ViolationsTable.jsx
└── tests/                                          (mirror of securitytxt/tests/)
    ├── package.json
    ├── cypress.config.ts
    ├── Dockerfile
    ├── docker-compose.yml
    ├── ci.build.sh
    ├── ci.startup.sh
    ├── ci.postrun.sh
    ├── env.run.sh
    ├── set-env.sh
    ├── provisioning-manifest-build.yml
    ├── provisioning-manifest-snapshot.yml
    ├── .env.example
    └── cypress/
        ├── e2e/
        │   ├── 01-settingsRoundTrip.cy.ts
        │   ├── 02-permissions.cy.ts
        │   ├── 03-applicationPicker.cy.ts
        │   ├── 04-violationsListPagination.cy.ts
        │   └── 05-digestDryRun.cy.ts
        ├── fixtures/
        │   └── centralcsp/
        │       ├── workspaces.json
        │       ├── applications.json
        │       └── violations-page1.json
        └── support/
            ├── commands.ts
            └── e2e.ts
```

---

## 4. JCR / CND

File: `src/main/resources/META-INF/definitions.cnd`

```
<jnt = 'http://www.jahia.org/jahia/nt/1.0'>
<jmix = 'http://www.jahia.org/jahia/mix/1.0'>

[jnt:centralCspSettings] > jnt:content, jmix:autoPublish
 - apiKey (string)                        // secret, mandatory; never returned over GraphQL (masked)
 - applicationId (string)                 // CentralCSP application _id (mandatory once configured)
 - applicationName (string)               // resolved cache for display (optional)
 - workspaceId (string)                   // optional — only set if picker used
 - workspaceName (string)                 // optional — display cache
 - digestEnabled (boolean) = false
 - digestCronExpression (string) = '0 0 8 * * ?'   // daily 08:00 server time, Quartz cron
 - digestRecipients (string) multiple     // RFC 5322 emails; zero or more values; empty array → falls back to site admin email at send time
 - webhookEnabled (boolean) = false
 - webhookUrl (string)                    // HTTPS only; never RFC1918/loopback/link-local/ULA/multicast (see §9 SSRF rules)
 - webhookSecret (string)                 // HMAC-SHA256 shared secret; SECRET — never returned over GraphQL, masked-on-read, write-only via mutation (same handling as apiKey)
 - slackEnabled (boolean) = false
 - slackWebhookUrl (string)               // SECRET — must start with 'https://hooks.slack.com/services/'; never returned over GraphQL; masked-on-read
 - apiKeyValidationStatus (string)        // enum: 'UNVALIDATED' | 'OK' | 'UNAUTHORIZED' | 'UNREACHABLE'; informational; last result of pre-save probe
 - lastCursor (date)                      // last violation createdAt seen by digest — advances per dispatcher rule (§8)
 - lastDigestRunAt (date)                 // operational telemetry
 - lastDigestStatus (string)              // 'success' | 'partial' | 'failure' | 'empty' (aggregate across channels)
 - lastDigestError (string)               // last aggregate failure message (truncated to 500 chars)
 - channelStatuses (string) multiple      // serialized per-channel status records: '<name>|<lastDeliveryAtISO>|<lastStatus>|<truncatedError>' (informational; UI parses)
```

**Recipients storage choice:** `digestRecipients` is modeled as a **multi-valued JCR String property** (`String[]`), not a comma-string. Rationale: JCR enforces structural separation (no ambiguity around commas inside display names, no parsing on every read), the GraphQL field becomes a typed `[String!]!`, and the React chip input maps 1-to-1 to array elements. The mutation accepts `[String!]` and validates each element against RFC 5322 server-side. i18n labels: `label.digestRecipients`, `label.webhookEnabled`, `label.webhookUrl`, `label.webhookSecret`, `label.slackEnabled`, `label.slackWebhookUrl`, `label.apiKeyValidationStatus.{ok,unauthorized,unreachable,unvalidated}`.

**Breaking change:** the singular `digestRecipient` property from spec v1 is **renamed** to `digestRecipients` (multi-valued). Pre-1.0 — no migration tooling.

**Naming justification:** `jnt:centralCspSettings` follows the same convention as `jnt:bruteForceLoginProtection` and `jnt:securitytxt` — singular, camelCase, prefixed with the module domain. Parent path is `/sites/{siteKey}/centralcsp` (lowercase node name, consistent with `securitytxt`).

**Property notes**

- `apiKey` is stored as a plain JCR string — see §5 for threat model. It is **never** returned by any GraphQL query; the query exposes `hasApiKey: Boolean` and `apiKeyMasked: String` (last 4 chars only).
- `lastCursor` is the **single source of truth** for digest progression. On first activation it is `null`, meaning "start from now" (digest job sets it to `now()` minus 1 minute on first run to avoid re-emailing historical data).
- `digestCronExpression` is validated against Quartz cron grammar on write.

---

## 5. Secret storage (API key, webhook secret, Slack URL)

**Decision: plaintext JCR string properties on `jnt:centralCspSettings`, protected by ACL + permission `siteAdminCentralCsp`, never returned over GraphQL.** The same rationale and operational rules apply uniformly to `apiKey`, `webhookSecret`, and `slackWebhookUrl` (the Slack URL is treated as a bearer-token-equivalent secret because anyone holding it can post into the channel).

Rejected alternatives:

- **OSGi config (`ManagedService`)** — single config per server, but we need per-site keys (a Jahia server hosts multiple sites). Rejected.
- **`EncryptionUtils` / Jahia keystore** — adds encryption at rest but the key is still recoverable by anything running in-process; the marginal benefit vs. complexity is low when the JCR row itself is already root-only readable. Treat as a P2 follow-up if security review demands at-rest encryption.

**Threat model (2–3 lines):**

The API key gives read access to a tenant's CentralCSP data (violations, workspaces) — no write/billing surface. Confidentiality risks: (1) JCR export/backup leakage — mitigated by ACL + never logging the key; (2) GraphQL exfiltration — mitigated by never returning the value (only `hasApiKey` + last-4 mask); (3) email/log leakage — composers and clients must redact. Threats out of scope: in-process JVM memory access by other modules (no isolation possible without HSM).

**Operational rules** (enforced in code, checked by security review):

1. Never `log.info`/`debug` any secret. `CentralCspClient.toString()` masks the API key; channel implementations never log `webhookSecret` or the full `slackWebhookUrl`.
2. `GqlCentralCspSettings` exposes only `hasApiKey` + `apiKeyMasked` (last 4), `hasWebhookSecret`, `webhookUrlMask` (e.g. `https://hooks.example.com/...xyz` — scheme + host + last 4 of path), and `slackWebhookUrlMask` (e.g. `https://hooks.slack.com/services/...wxyz`). Raw values are **never** returned.
3. Mutation accepts `apiKey: String`, `webhookSecret: String`, `slackWebhookUrl: String` but ignores empty/null per field (keep previous value). Separate clear mutations: `clearCentralCspApiKey`, `clearCentralCspWebhookSecret`, `clearCentralCspSlackWebhookUrl`.
4. ACL on `/sites/{siteKey}/centralcsp` denies read to non-site-admins (inherited from site, plus explicit grant of `siteAdminCentralCsp`).
5. All three secrets follow the same `hasX` / last-4-mask / write-only pattern; no code path may emit them in errors, GraphQL responses, or log lines (see §9).

---

## 6. Java backend

### 6.1 Constants

`org.jahia.community.centralcsp.CentralCspConstants`

| Constant | Value | Purpose |
|---|---|---|
| `MODULE_KEY` | `"centralcsp"` | JCR child node name |
| `NODETYPE_SETTINGS` | `"jnt:centralCspSettings"` | |
| `PERMISSION` | `"siteAdminCentralCsp"` | |
| `DEFAULT_API_BASE_URL` | `"https://api.centralcsp.com"` | |
| `DEFAULT_HTTP_TIMEOUT_SECONDS` | `15` | connect + read |
| `DEFAULT_DIGEST_CRON` | `"0 0 8 * * ?"` | daily 08:00 |
| `JOB_GROUP` | `"CentralCspDigest"` | Quartz group |
| `JOB_NAME_PREFIX` | `"CentralCspDigestJob-"` | suffix = siteKey |
| `MAX_VIOLATIONS_PER_DIGEST` | `1000` | one API page; never paginate inside the digest job |
| `MAX_ERROR_MSG_LENGTH` | `500` | for `lastDigestError` truncation |

### 6.2 HTTP client

`org.jahia.community.centralcsp.client.CentralCspClient` (`@Component(service = CentralCspClient.class)`)

```java
public final class CentralCspClient {
    public CentralCspClient();                                   // OSGi-managed
    public List<Workspace> listWorkspaces(String apiKey)         throws CentralCspApiException;
    public List<Application> listApplications(String apiKey, String workspaceId) throws CentralCspApiException;
    public CspViolationPage listViolations(String apiKey, String applicationId,
                                           Instant after, int limit) throws CentralCspApiException;
    // overload used by digest: pulls one page up to MAX_VIOLATIONS_PER_DIGEST, after=lastCursor
    public CspViolationPage listViolationsSince(String apiKey, String applicationId,
                                                Instant after) throws CentralCspApiException;
}
```

- Builds OkHttp client lazily, with a 15 s timeout, HTTPS-only (`builder.followSslRedirects(false)` and an interceptor that throws if the resolved URL is not `https://`).
- Adds header `Authorization: <apiKey>` (no `Bearer` prefix — verified against `api_centralcsp/README.md` line 16).
- Parses JSON with Jackson; DTOs are simple POJOs.
- On HTTP 401 throws `CentralCspApiException(UNAUTHORIZED)`; 429 → `RATE_LIMITED` (with `Retry-After` if present); 5xx → `SERVER_ERROR`.

`CentralCspApiException` carries a `Kind` enum: `UNAUTHORIZED`, `NOT_FOUND`, `RATE_LIMITED`, `SERVER_ERROR`, `NETWORK`, `MALFORMED_RESPONSE`.

### 6.3 Settings service

`org.jahia.community.centralcsp.service.CentralCspSettingsService` (interface)
`org.jahia.community.centralcsp.service.CentralCspSettingsServiceImpl` (`@Component(service = CentralCspSettingsService.class)`)

```java
public interface CentralCspSettingsService {
    SiteSettings read(String siteKey)                         throws RepositoryException;   // never returns apiKey value
    String readApiKey(String siteKey)                         throws RepositoryException;   // system-session only; package-private to digest + client
    void   save(String siteKey, SiteSettings patch)           throws RepositoryException;   // partial update
    void   clearApiKey(String siteKey)                        throws RepositoryException;
    void   advanceCursor(String siteKey, Instant cursor)      throws RepositoryException;
    void   recordDigestRun(String siteKey, String status, String error) throws RepositoryException;
    String resolveDefaultRecipient(String siteKey)            throws RepositoryException;   // returns site admin's email
}
```

- All reads/writes use `JCRTemplate.doExecuteWithSystemSession`.
- `read` does permission check via caller session (matches `SecurityTxtQueryExtension`).
- `SiteSettings` is an immutable POJO with builder; mutation passes a builder with only set fields; `null` field = keep previous.

### 6.4 Scheduled digest job

**Mechanism (decision):** Quartz `BackgroundJob` (subclass of `org.jahia.services.scheduler.BackgroundJob`) **scheduled dynamically per site** by an OSGi `@Component` that owns the trigger lifecycle. Rationale: a single static Spring bean (as in `report-users-and-groups`) hard-codes one cron expression server-wide, which doesn't fit a per-site configurable schedule. The dynamic scheduler reads each site's `digestCronExpression` from JCR and (un)schedules a `CronTrigger` per site.

`org.jahia.community.centralcsp.digest.CentralCspDigestScheduler`

```java
@Component(immediate = true, service = CentralCspDigestScheduler.class)
public class CentralCspDigestScheduler {
    @Activate     void activate();         // scan all sites, schedule jobs for those with digestEnabled=true
    @Deactivate   void deactivate();       // unschedule all jobs owned by this module
    public void rescheduleSite(String siteKey);   // called from mutation after save
    public void unscheduleSite(String siteKey);   // called when digestEnabled flipped to false
    public void runNowForSite(String siteKey);    // manual trigger (used by "Send test digest" button)
}
```

Job: `org.jahia.community.centralcsp.digest.CentralCspDigestJob extends BackgroundJob`

- Reads `siteKey` from `JobDataMap`.
- Calls `CentralCspSettingsService.read(siteKey)`, fetches `lastCursor`, calls `CentralCspClient.listViolationsSince(apiKey, appId, cursor)`.
- If `data.isEmpty()`: records `lastDigestStatus="empty"` and **does not dispatch** (and does not advance cursor).
- If non-empty: builds a single canonical `DigestPayload` (see §6.5) and hands it to `NotificationDispatcher`, which fans out to every enabled channel in parallel. Cursor advancement, aggregate status, and per-channel status are recorded per the dispatcher's rules (§6.5, §8).

`META-INF/spring/centralcsp-scheduler.xml`: **optional**. Used only to ensure Quartz scheduler bean is materialised in classloader; primary scheduling is via the `CentralCspDigestScheduler` component. The XML is a stub that wires the Quartz `SchedulerFactoryBean` reference (parent `jobSchedulingBean`) so we can `SchedulerService.getScheduler().scheduleJob(...)` programmatically.

### 6.5 Notification dispatcher & channels

#### 6.5.1 `DigestPayload` — canonical immutable record

`org.jahia.community.centralcsp.digest.DigestPayload` — built once per tick by the digest job and shared across all enabled channels:

```java
public record DigestPayload(
    String siteName,
    String siteKey,
    String applicationName,
    String applicationId,
    Instant windowFrom,
    Instant windowTo,
    List<CspViolation> violations,   // already escaped/sanitized at construction (see §9)
    int totalCount,
    String linkBackUrl               // absolute URL to /jahia/administration/{siteKey}/centralcsp?tab=violations
) {}
```

Violation fields are escaped/sanitized **at payload construction** (single chokepoint), so channels never receive raw untrusted strings. URL fields are validated as `https?://` only or rendered as inert text.

#### 6.5.2 `NotificationChannel` interface

```java
public interface NotificationChannel {
    String name();                                              // "email" | "webhook" | "slack"
    boolean isEnabled(SiteSettings settings);
    DeliveryResult deliver(DigestPayload payload, SiteSettings settings) throws DeliveryException;
}
```

Three OSGi implementations, each `@Component(service = NotificationChannel.class)`:

- `EmailChannel`
- `WebhookChannel`
- `SlackChannel`

`DeliveryResult` carries `{channelName, success, attemptedAt, durationMs, statusCode (HTTP), redactedError}`. `DeliveryException` messages are pre-redacted (never contain secrets — see §9).

#### 6.5.3 `NotificationDispatcher`

`@Component(service = NotificationDispatcher.class)`:

- Resolves all enabled channels for the site.
- Calls each enabled channel in parallel on a bounded executor (max 3 concurrent — one per channel kind).
- Collects per-channel `DeliveryResult`; aggregates into `DigestRunOutcome { allSucceeded, anySucceeded, perChannel }`.
- **Cursor advancement rule (decision):** advance `lastCursor` to the latest `createdAt` in the batch **iff `anySucceeded == true` AND `payload.totalCount > 0`**. Rationale: stricter "all-channels-succeeded" would block forward progress whenever any single channel is flaky (e.g., Slack rate limit), causing the same violations to be re-sent to the channels that did succeed on every subsequent tick — a worse failure mode than "potential miss on the failing channel" because retry-from-cursor cannot un-send what already shipped to the healthy channels.
- Persists aggregate `lastDigestStatus` (`success` if all succeeded, `partial` if some, `failure` if none) and per-channel `channelStatuses` for the UI.
- Per-channel retry: **zero retries within a tick** (see §8). The next scheduled tick will reattempt the failed channels using the new cursor — meaning those channels may miss intervening violations; this is documented to admins via the channel-status badge.

#### 6.5.4 `EmailChannel`

- Uses `MailService.getInstance()` (matches `BruteForceLoginProtectionAuthValve` and `CloudSupportTokenUtils`).
- Resolves recipients: `digestRecipients` if non-empty, else falls back to `[siteAdminEmail]` (see §8). Multi-recipient delivery uses one `MailService.sendMessage(...)` call with the recipient list in `to` (no BCC fan-out — site admins are not confidential among themselves).
- Builds **HTML body** from `email-templates/digest.html.template` and **text body** from `email-templates/digest.text.template`. `MailService.sendMessage(sender, recipients, cc, bcc, subject, textBody, htmlBody)`.
- Sender: `mailService.defaultSender()` (Jahia-configured).
- Subject: `[{server}] CentralCSP digest — {appName} — {N} new violation(s)` (where `{server}` = `SettingsBean.getServer()` with the same fallback chain as `jcr-account-creation-notification`).
- Templates use plain `{placeholder}` substitution (not Velocity). Values are already escaped by `DigestPayload`.
- Caps the body at the first 100 violations + a "see UI for full list" footer when more arrived in one window.

#### 6.5.5 `WebhookChannel`

- POST `application/json` to `webhookUrl`.
- Headers:
  - `Content-Type: application/json; charset=utf-8`
  - `X-CentralCSP-Event: digest`
  - `X-CentralCSP-Signature: sha256=<hex>` where `<hex>` = `HMAC-SHA256(webhookSecret, rawBodyBytes)`
  - `X-CentralCSP-Timestamp: <unix-seconds>` (also covered by the HMAC: signature input is `<timestamp>.<rawBody>` to prevent replay)
  - `User-Agent: jahia-centralcsp/<bundle-version>`
- JSON body shape (Jackson-serialized; never string-concatenated):

  ```json
  {
    "version": 1,
    "event": "digest",
    "site": { "key": "mySite", "name": "My Site" },
    "application": { "id": "abc123", "name": "My App" },
    "window": { "from": "2026-05-20T08:00:00Z", "to": "2026-05-20T09:00:00Z" },
    "violations": [ { "id": "...", "createdAt": "...", "directive": "...", "blockedURI": "...", "documentURI": "...", "blockedOrigin": "...", "documentOrigin": "...", "browserName": "...", "browserVersion": "...", "browserPlatform": "...", "policy": "...", "disposition": "...", "statusCode": 0 } ],
    "count": 42,
    "link": "https://jahia.example.com/jahia/administration/mySite/centralcsp?tab=violations"
  }
  ```

- Timeouts: 10 s connect / 30 s read.
- SSRF defenses: mandatory (see §9 — applied at mutation time on the URL, and re-checked at request time including on each redirect).
- Max 3 redirects, each re-validated against the SSRF allowlist.
- Response size cap: 64 KiB (response body is read only to surface a useful error message).
- Treats any 2xx as success; any other status (or timeout) as `DeliveryException` with redacted message (status code + first 200 chars of body, no URL, no secret).

#### 6.5.6 `SlackChannel`

- POST `application/json` to `slackWebhookUrl` (Slack Incoming Webhook).
- Payload uses Slack Block Kit (Jackson-serialized):
  - 1 × `header` block — `"CentralCSP digest — {appName} ({N} new)"`.
  - 1 × `section` block — summary: site, application, window range, link button (`accessory` of type `button`).
  - Up to **N = 10** `section` blocks, one per top violation, each showing `directive`, truncated `blockedURI`, `createdAt`. Overflow → a final `context` block: `"+ {M} more — view all in Jahia"` with the link-back URL.
  - All text fields are `mrkdwn` with Slack-escaping (`& < >` → `&amp; &lt; &gt;` per Slack spec) applied on top of the payload's HTML escape (Slack's escape rules differ from HTML — applied by a small `SlackText.escape(String)` helper).
- Timeouts: 10 s / 30 s.
- SSRF defenses + `https://hooks.slack.com/services/` prefix check (see §9).
- 200 with body `ok` → success; everything else → `DeliveryException` with redacted message (status code + first 200 chars, never the URL).

### 6.6 GraphQL extensions

`org.jahia.community.centralcsp.graphql.CentralCspGraphQLExtensionsProvider` — empty `@Component implements DXGraphQLExtensionsProvider` (same shape as `SecurityTxtGraphQLExtensionsProvider`).

**Queries** (`@GraphQLTypeExtension(DXGraphQLProvider.Query.class)`, class `CentralCspQueryExtension`):

| Field | Args | Returns | Description |
|---|---|---|---|
| `centralCspSettings` | `siteKey: String!` | `GqlCentralCspSettings` | settings without raw apiKey; null if site missing |
| `centralCspWorkspaces` | `siteKey: String!` | `[GqlCentralCspWorkspace!]!` | proxies `GET /workspaces` using the stored key |
| `centralCspApplications` | `siteKey: String!, workspaceId: String!` | `[GqlCentralCspApplication!]!` | proxies `GET /workspaces/{wid}/applications` |
| `centralCspViolations` | `siteKey: String!, after: String, limit: Int` | `GqlCentralCspViolationPage` | proxies violations endpoint; `after` is ISO-8601 |
| `centralCspDigestStatus` | `siteKey: String!` | `GqlCentralCspDigestStatus` | `{lastDigestRunAt, lastDigestStatus, lastDigestError, lastCursor, nextFireTime}` |

**Mutations** (class `CentralCspMutationExtension`):

| Field | Args | Returns | Description |
|---|---|---|---|
| `updateCentralCspSettings` | `siteKey: String!, apiKey: String, workspaceId: String, applicationId: String, applicationName: String, digestEnabled: Boolean, digestCronExpression: String, digestRecipients: [String!], webhookEnabled: Boolean, webhookUrl: String, webhookSecret: String, slackEnabled: Boolean, slackWebhookUrl: String` | `GqlCentralCspSettings` | partial update; empty/null per-field ignored (keep prior); cron + URLs validated; **if `apiKey` is supplied and non-blank, the mutation FIRST probes `GET /workspaces` with that key — see API-key probe rules below** |
| `clearCentralCspApiKey` | `siteKey: String!` | `Boolean` | removes apiKey property |
| `clearCentralCspWebhookSecret` | `siteKey: String!` | `Boolean` | removes webhookSecret property |
| `clearCentralCspSlackWebhookUrl` | `siteKey: String!` | `Boolean` | removes slackWebhookUrl property (also flips `slackEnabled=false`) |
| `sendCentralCspTestDigest` | `siteKey: String!, channels: [String!]` | `GqlCentralCspTestDigestResult` | runs job once, ignoring cursor (fetches last 24 h), does not advance cursor; `channels` defaults to all currently enabled (`null` or empty list = all enabled); per-channel result returned so the UI can light up individual badges |
| `resetCentralCspCursor` | `siteKey: String!, cursor: String` | `Boolean` | manual cursor override (ISO-8601); cursor=null → unset (next run = "since now") |

**API-key probe-on-save (decision):** when `apiKey` is supplied and non-blank, `updateCentralCspSettings` performs a `GET /workspaces` probe against `DEFAULT_API_BASE_URL` (or test override) **before** persisting any field:

- HTTP 200 → persist all fields atomically; set `apiKeyValidationStatus = OK`.
- HTTP 401 or 403 → **abort the entire mutation**, persist nothing, throw a typed GraphQL error with extensions `{ code: "INVALID_API_KEY", channel: null }`. UI surfaces a blocking validation pill.
- HTTP 5xx / connect timeout / network error → persist all fields, set `apiKeyValidationStatus = UNREACHABLE`, return the settings with a non-blocking warning marker in `apiKeyValidationStatus`. UI surfaces a warning pill but the save succeeds.
- Probe timeout: hard-cap 10 s connect / 10 s read so the mutation does not block the UI thread on a slow tenant.

If `apiKey` is **not** supplied in the mutation (i.e. only other fields are being updated), no probe runs and `apiKeyValidationStatus` is unchanged.

**Webhook/Slack URL validation:** `webhookUrl` and `slackWebhookUrl` go through the SSRF allowlist (§9) at mutation time before persisting. Rejection throws a typed error with extensions `{ code: "WEBHOOK_URL_NOT_ALLOWED", channel: "webhook" | "slack" }`.

All ops permission-checked exactly like `SecurityTxtQueryExtension`:

```java
final JCRSessionWrapper callerSession = JCRSessionFactory.getInstance().getCurrentUserSession();
if (!callerSession.nodeExists(sitePath)
    || !callerSession.getNode(sitePath).hasPermission(CentralCspConstants.PERMISSION)) {
    throw new AccessDeniedException(CentralCspConstants.PERMISSION);
}
```

**GraphQL types**

```graphql
type GqlCentralCspSettings {
  siteKey: String!
  hasApiKey: Boolean!
  apiKeyMasked: String              # "****abcd" or null
  apiKeyValidationStatus: String!   # "UNVALIDATED" | "OK" | "UNAUTHORIZED" | "UNREACHABLE"
  workspaceId: String
  workspaceName: String
  applicationId: String
  applicationName: String
  digestEnabled: Boolean!
  digestCronExpression: String!
  digestRecipients: [String!]!       # configured recipients (may be empty → fallback applies)
  effectiveRecipients: [String!]!    # resolved list the email channel will use
  webhookEnabled: Boolean!
  webhookUrlMask: String             # "https://hooks.example.com/...xyz" or null
  hasWebhookSecret: Boolean!
  slackEnabled: Boolean!
  slackWebhookUrlMask: String        # "https://hooks.slack.com/services/...wxyz" or null
  channelStatuses: [GqlCentralCspChannelStatus!]!
  lastCursor: String                 # ISO-8601 or null
}

type GqlCentralCspChannelStatus {
  name: String!                      # "email" | "webhook" | "slack"
  enabled: Boolean!
  lastDeliveryAt: String             # ISO-8601 or null
  lastStatus: String                 # "success" | "failure" | "skipped" | null
  lastError: String                  # redacted; never contains secrets or full URLs
}

type GqlCentralCspTestDigestResult {
  triggered: Boolean!
  perChannel: [GqlCentralCspChannelStatus!]!
}

type GqlCentralCspWorkspace { id: String!, name: String! }
type GqlCentralCspApplication { id: String!, name: String!, url: String }

type GqlCentralCspViolation {
  id: String!
  application: String
  policy: String
  documentURI: String
  documentOrigin: String
  blockedURI: String
  blockedOrigin: String
  directive: String
  disposition: String
  statusCode: Int
  browserName: String
  browserVersion: String
  browserPlatform: String
  createdAt: String!             # ISO-8601
}

type GqlCentralCspViolationPage {
  data: [GqlCentralCspViolation!]!
  nextCursor: String             # null → end of stream
  limit: Int!
}

type GqlCentralCspDigestStatus {
  lastDigestRunAt: String
  lastDigestStatus: String       # 'success' | 'failure' | 'empty' | null
  lastDigestError: String
  lastCursor: String
  nextFireTime: String           # from Quartz scheduler
}
```

### 6.7 Permission

`src/main/import/permissions.xml`:

```xml
<?xml version="1.0" encoding="UTF-8"?>
<permissions xmlns:jcr="http://www.jcp.org/jcr/1.0" xmlns:j="http://www.jahia.org/jahia/1.0">
    <site-admin jcr:primaryType="jnt:permission">
        <siteAdminCentralCsp jcr:primaryType="jnt:permission"/>
    </site-admin>
</permissions>
```

`src/main/import/repository.xml`: copy `securitytxt`'s shape, replacing `securitytxt` → `centralcsp` and including a `centralcsp.png` icon under `templates/files/`.

---

## 7. React frontend

### 7.1 Admin route registration

`src/javascript/CentralCsp/register.jsx`:

```js
registry.add('adminRoute', 'centralcsp', {
    icon: window.jahia.moonstone.toIconComponent('Shield'),
    targets: ['administration-sites:999'],
    requiredPermission: 'siteAdminCentralCsp',
    label: 'centralcsp:label.menu_entry',
    isSelectable: true,
    render: () => React.createElement(CentralCspRoute)
});
```

URL: `/jahia/administration/{siteKey}/centralcsp`.

### 7.2 Component tree — single page with tabs

**Decision: single admin route key (`centralcsp`) with an in-page tab bar (`Settings` / `Violations`).** Rejected: registering two adjacent routes (`centralcsp` + `centralcsp-violations`). Rationale: both views share the same site context, same permission, same data dependencies (settings drive whether violations are reachable). A single registry entry keeps the left navigation lean and lets the Violations tab gracefully show an empty state when the API key/applicationId is not yet set.

```
CentralCspRoute
├── PageHeader (Title + tabs: "Settings" | "Violations" using Moonstone <Tabs>)
├── if tab === 'settings' → CentralCspSettings
│       ├── Field: API key (password input, write-only; shows ****abcd if set; "Clear key" button; inline validation pill from `apiKeyValidationStatus`: Validated / Unauthorized (blocking) / Unreachable (warning) / Unvalidated)
│       ├── ApplicationPicker (uses centralCspWorkspaces + centralCspApplications) — see §7.3
│       ├── Field: Digest enabled (toggle)
│       ├── Field: Digest cron expression (text input + validation hint)
│       ├── CollapsibleCard "Email digest" (aria-expanded + aria-controls)
│       │   ├── Toggle: enable email (binds the email channel on/off via digestRecipients presence + EmailChannel.isEnabled rule; effectively `effectiveRecipients` non-empty)
│       │   ├── ChipInput: Digest recipients (multi-value; one email per chip; validates each chip against RFC 5322 on commit)
│       │   ├── Hint: placeholder shows `effectiveRecipients` when list is empty
│       │   ├── Button: "Send test" (email-only) — calls sendCentralCspTestDigest with `channels:["email"]`
│       │   └── Status badge: last delivery / error (from channelStatuses)
│       ├── CollapsibleCard "Webhook"
│       │   ├── Toggle: webhookEnabled
│       │   ├── Field: webhookUrl (text; client-side https:// hint; server enforces SSRF rules)
│       │   ├── Field: webhookSecret (password; write-only; shows hasWebhookSecret indicator; "Clear secret" button)
│       │   ├── Hint: signature header + JSON shape link to docs
│       │   ├── Button: "Send test" → channels:["webhook"]
│       │   └── Status badge
│       ├── CollapsibleCard "Slack"
│       │   ├── Toggle: slackEnabled
│       │   ├── Field: slackWebhookUrl (password; write-only; shows slackWebhookUrlMask if set; "Clear URL" button)
│       │   ├── Hint: "must start with https://hooks.slack.com/services/"
│       │   ├── Button: "Send test" → channels:["slack"]
│       │   └── Status badge
│       ├── Buttons: Save | Cancel | Send test digest (all enabled channels) | Reset cursor
│       └── DigestStatusPanel (read-only; aggregate from centralCspDigestStatus + per-channel from channelStatuses)
└── if tab === 'violations' → CentralCspViolations
        └── ViolationsTable (Moonstone table) with "Load more" button driven by nextCursor
```

Tab state is preserved in the URL via a `?tab=` query param so reloading and back-button work.

### 7.3 Application picker — decision: **yes, ship the picker**

Justification: workspace/application IDs are opaque 24-char strings that admins cannot meaningfully verify. The cost is one extra GraphQL call after the API key is entered; we already have to call CentralCSP to validate the key. **Picker UX:**

1. User types/pastes API key → unsaved.
2. On `onBlur` of the API key field, if non-empty, frontend calls `centralCspWorkspaces` (the key is sent server-side via the mutation, but for validation we need either a "preview" mutation or to save first). **Decision: require Save before picker activates** — the picker reads the key from JCR. Visible UX: "Save your API key first to load workspaces". This avoids ever transporting the raw key back to the client.
3. After Save, picker shows two cascading Moonstone `<Dropdown>`s (Workspace → Application).
4. Selecting an application immediately calls `updateCentralCspSettings` with `applicationId` and the cached `applicationName`.

### 7.4 GraphQL operations called by the UI

(All mirror backend names exactly — see §6.6.)

`GET_CENTRALCSP_SETTINGS`, `GET_CENTRALCSP_WORKSPACES`, `GET_CENTRALCSP_APPLICATIONS`, `GET_CENTRALCSP_VIOLATIONS`, `GET_CENTRALCSP_DIGEST_STATUS`, `UPDATE_CENTRALCSP_SETTINGS`, `CLEAR_CENTRALCSP_API_KEY`, `SEND_CENTRALCSP_TEST_DIGEST`, `RESET_CENTRALCSP_CURSOR`.

### 7.5 i18n

- Bundle namespace: `centralcsp`
- Files: `src/main/resources/resources/centralcsp.properties` (en, default), `centralcsp_fr.properties` (fr)
- Keys grouped under `label.*`, `placeholder.*`, `errors.*`, `success.*`, `digest.*`, `violations.*`, `tab.*`.
- CSS Modules prefix: `ccsp_` (matches the per-module convention in `bflp_`, `jacn_`, `rug_`).

### 7.6 Accessibility — starter checklist (to be expanded by `accessibility-lead`)

Frontend implementer MUST satisfy at minimum:

1. **Semantic labels**: every `Input`/`Dropdown` wrapped in `<Field label={…} id={…}>` with the `id` referenced by the inner control. No floating placeholders as labels.
2. **Required-field semantics**: `aria-required="true"` on Cron, API key (when no key yet set), Application.
3. **Error association**: validation messages get `id="ccsp-{field}-error"` and the input gets `aria-invalid="true"` + `aria-describedby="ccsp-{field}-error"`. Mirror `SecurityTxtSettings.jsx`.
4. **Tabs**: use Moonstone's `<Tabs>` (already implements `role="tablist"`/`tab`/`tabpanel`). On tab change, move focus to the panel heading (`tabindex="-1"` + `.focus()`).
5. **Status announcements**: keep two fixed-role live regions in the DOM (mirror `SecurityTxtSettings`'s `role="status"` + `role="alert"` pattern) for save/test-digest results. Roles must not mutate post-mount.
6. **Keyboard operability**: every actionable control reachable by Tab in DOM order; no `tabindex>0`. "Load more" button on violations table is a real `<button>`, not a div.
7. **Focus management on Save**: on validation failure, focus the first errored field (mirror `firstErrorId?.focus()` pattern).
8. **Contrast**: digest status colours (success/warn/error) must hit WCAG AA against the Moonstone neutral background — re-use Moonstone tokens, do not hardcode hex.
9. **Violations table**: real `<table>` with `<caption>` (visually hidden), `<th scope="col">`, and a programmatic row count exposed via `aria-rowcount`.
10. **External links**: any `target="_blank"` link gets `rel="noreferrer"` plus a visually-hidden "(opens in new tab)" span (matches `SecurityTxtSettings`).
11. **Reduced motion**: no auto-refresh polling on the violations tab; refresh is user-initiated via button.
12. **Language**: page sets `document.title` per `siteKey` (mirror M-07 pattern in `SecurityTxtSettings`) and inherits `lang` from the Jahia shell.
13. **Chip input (recipients)**: implement the recipient field as an accessible chip input — `Enter` commits the current text as a chip (after RFC 5322 validation), `Backspace` on an empty input removes the last chip, `Arrow Left/Right` navigates between chips. Each chip is a focusable element with an accessible name (`aria-label="{email}, recipient"`) and a remove button (`aria-label="Remove {email}"`). Invalid chips are marked `aria-invalid="true"` with a sibling error message linked via `aria-describedby`. Prefer Moonstone's chip component if available; otherwise a comma-on-blur tokenizer wrapped in the same keyboard semantics.
14. **Collapsible cards (channels)**: each card uses the disclosure pattern — a `<button aria-expanded="{bool}" aria-controls="{panelId}">` header and a panel with `id="{panelId}"`. Collapsed cards remove their inner controls from the tab order (`hidden` attribute, not just `display:none` via CSS, to keep AT in sync).
15. **Channel status badge**: visual color + an accessible text equivalent (`<span class="sr-only">Last delivery: success at {time}</span>`). The badge is not the only carrier of status meaning (color-blind safe).

---

## 8. Scheduling & digest semantics

| Aspect | Value / Rule |
|---|---|
| **Scheduler** | Quartz, programmatic per-site cron triggers (see §6.4) |
| **Default cron** | `0 0 8 * * ?` (08:00 daily, server TZ) |
| **Allowed cron** | any valid Quartz expression where the minimum interval ≥ 15 min (enforced by parsing the next two fire times in the mutation and rejecting < 900 s gap) |
| **Page size per run** | one API page, `limit=1000`, **no internal pagination loop** (intentional cap to bound mail size and API quota) |
| **Channels** | Email, Webhook, Slack — each independently enableable per site; all three fed by the same `DigestPayload` (built once per tick) |
| **Transient API failure (CentralCSP)** | log + `recordDigestRun("failure", msg)` → **do not dispatch, do not advance cursor**; next scheduled run retries naturally |
| **Permanent (401) failure (CentralCSP)** | same as above; UI surfaces `lastDigestStatus="failure"` with the truncated message, prompting admin to refresh the key |
| **429 (rate limit) (CentralCSP)** | treat as transient; do not retry inside the job tick — next scheduled tick will try again |
| **Per-channel delivery failure** | recorded in `channelStatuses[<channel>]` with redacted error; **no retry inside the tick** (defer to next scheduled tick). Channels that succeed are recorded as `success`; aggregate `lastDigestStatus` is `success` (all OK), `partial` (some OK), or `failure` (none OK). |
| **Cursor advancement rule** | **Advance `lastCursor` to the latest `createdAt` in the batch iff at least one channel succeeded AND the batch was non-empty** (`anySucceeded && totalCount > 0`). Empty pages never advance the cursor. Rationale: a stricter "all-channels-succeeded" rule would re-deliver to healthy channels on every tick whenever any one channel was flaky — a worse failure mode than the documented "potentially missed delivery on the failing channel". |
| **First-run behaviour** | if `lastCursor` is null and digest just got enabled: set cursor to `Instant.now().minus(60s)`, persist, and skip dispatch this tick (next tick = real digest). Prevents an avalanche of historical violations on activation. |
| **Email subject** | `[{server}] CentralCSP digest — {applicationName} — {N} new violation(s)` |
| **Email body** | HTML + text fallback. Top: site name, application name, window range (`lastCursor` → max `createdAt` in batch). Body: table with `createdAt`, `directive`, `blockedURI`, `documentURI`, `browserName`. Footer: link to `/jahia/administration/{siteKey}/centralcsp?tab=violations`. **Every value HTML-escaped at `DigestPayload` construction.** |
| **Empty batches** | no dispatch; `lastDigestStatus="empty"` recorded for visibility |
| **Manual "Send test digest"** | uses `now() - 24h` as the cursor; does **not** persist or advance the real cursor; dispatches only to the channels listed in the mutation's `channels` arg (default = all currently enabled). Subject prefixed with `[TEST]` (email); `event: "digest.test"` (webhook); header block annotated `[TEST]` (Slack). |
| **Recipient resolution (email channel)** | `digestRecipients` if non-empty, else first user with `siteAdmin` permission on the site (via `JahiaUserManagerService` + email property); else `MailService.defaultRecipient()`. Mutation stores empty array → service falls back at send-time so admin changes propagate automatically. Each configured recipient validated against RFC 5322. |
| **Outbound rate limiting** | at most one outbound call per channel per scheduled tick (see §9) — defends a misconfigured 1-minute cron from hammering external endpoints, independent of cron-minimum enforcement |
| **Concurrency** | Quartz `@DisallowConcurrentExecution` on `CentralCspDigestJob` to prevent overlap if a previous run is slow |
| **Notification throttling** | not needed for digest itself, but on repeated 401s log only once per hour (mirror `NOTIFICATION_THROTTLE_SECONDS` from brute-force module) |

---

## 9. Security checklist (feeds reviewer)

1. **API key confidentiality** — stored as plain JCR property; never logged; `toString()` masks it; no GraphQL field exposes raw value; only `apiKeyMasked` (last 4) and `hasApiKey` returned.
2. **GraphQL permission gate** — every query and mutation runs the caller-session `hasPermission(siteAdminCentralCsp)` check on `/sites/{siteKey}` **before** any system-session work. Mirror the exact pattern from `SecurityTxtQueryExtension`.
3. **HTML escaping (untrusted CSP violation data)** — `blockedURI`, `documentURI`, `blockedOrigin`, `documentOrigin`, `directive`, `policy`, and `browserName` come from arbitrary origins reported by browsers. In the **email**: `StringEscapeUtils.escapeHtml4` every value before substitution into `digest.html.template`. In the **React UI**: render via React text nodes (default escapes), never `dangerouslySetInnerHTML`; URLs displayed as text, not active links unless prefixed-and-validated (`https?://` only).
4. **HTTPS-only outbound** — `CentralCspClient` rejects any non-`https://` URL (interceptor); does **not** disable TLS validation; uses platform-default truststore.
5. **Rate limit handling** — handle 429 from CentralCSP as transient; never auto-retry inside one tick; surface to UI via `lastDigestStatus`.
6. **CSRF** — Jahia GraphQL endpoint CSRF protection is handled by the platform's `graphql-dxm-provider`; the module adds none of its own JAX-RS endpoints, so there is no additional CSRF surface.
7. **Email injection** — each entry in `digestRecipients` validated against RFC 5322; reject CR/LF in any element; subject substitutions HTML-escaped and CR/LF-stripped. Multi-recipient delivery uses one mail with multiple `to` addresses; never concatenate the list into a single string.
8. **Cron injection / DoS** — mutation validates cron via `org.quartz.CronExpression(...)` (throws on invalid) and enforces minimum 15-min interval, preventing a runaway "every second" schedule.
9. **JCR write safety** — all writes use `JCRTemplate.doExecuteWithSystemSession` but only after caller-session permission check; mutations always call `session.save()` once at the end.
10. **Cursor tampering** — `resetCentralCspCursor` is admin-only (already gated). Worst case: re-emailing historical data to the same configured recipient — low impact.
11. **Logging hygiene** — log statements that mention violations log only counts and `createdAt` range, not URLs/directives (to avoid logging untrusted payloads). The reasoning: Jahia logs are often shipped to centralized log stores with broader read access than JCR.
12. **No secret exfiltration via GraphQL introspection** — schema only exposes types listed in §6.6; no field surfaces `apiKey`, `webhookSecret`, or `slackWebhookUrl` raw values.
13. **SSRF defense on outbound URLs (`webhookUrl` and `slackWebhookUrl`)** — required, applied (a) at mutation validation time and (b) at request time including on every redirect:
    - Scheme allowlist: `https://` only. Reject `http://`, `file://`, `gopher://`, etc.
    - Hostname resolution: resolve server-side; reject any address in **RFC1918** (10.0.0.0/8, 172.16.0.0/12, 192.168.0.0/16), **loopback** (127.0.0.0/8, ::1), **link-local** (169.254.0.0/16, fe80::/10), **unique-local** (fc00::/7), **multicast** (224.0.0.0/4, ff00::/8), **broadcast** (255.255.255.255), and **any IP matching Jahia's own resolved host(s)** (anti-self-call).
    - Hostname literal rejection: `localhost`, `*.local`, `*.internal`, `metadata.google.internal`, `169.254.169.254` (AWS/GCP metadata).
    - Redirect handling: max 3 redirects; **each redirect target is re-validated** through the same allowlist.
    - Response size cap: 64 KiB (defense against memory exhaustion via redirect-to-large-resource).
    - Slack channel additionally requires the URL to **start with** `https://hooks.slack.com/services/` (prefix match, not contain).
    - On rejection: typed GraphQL error `WEBHOOK_URL_NOT_ALLOWED` with `channel` discriminator; never echo the offending URL back in the error message (only the reason category).
14. **Webhook signature (HMAC)** — `X-CentralCSP-Signature: sha256=<hex>` computed over `<timestamp>.<rawBodyBytes>` using `webhookSecret` (HMAC-SHA256). Documented for receivers: use a constant-time comparison (`hmac.compare_digest` or equivalent) and verify the timestamp is within ±5 min of receiver clock to prevent replay. Algorithm is fixed at SHA-256 in v1 (no negotiation). Secret is never logged, never echoed in errors, never returned by GraphQL.
15. **Outbound rate limiting** — at-most-one outbound call **per channel per scheduled tick**; enforced inside `NotificationDispatcher`. This is a defense-in-depth layer in addition to the cron-minimum (§8): even if the cron-minimum check is bypassed (config drift, manual Quartz trigger), the dispatcher's per-tick cap holds.
16. **JSON serialization safety** — all webhook and Slack payloads are built with **Jackson** at default safe settings (no string concatenation, no manual JSON assembly). Jackson auto-escapes control chars (`U+0000`-`U+001F`), quotes, backslashes, and surrogate pairs. Slack `mrkdwn` text fields additionally go through `SlackText.escape` (`& < >` → `&amp; &lt; &gt;`) after JSON escaping. The Slack `text` of any block is hard-truncated to Slack's 3000-char limit per block.
17. **TLS for outbound channels** — OkHttp validates certificates against the JVM default truststore; rejects expired, self-signed, and hostname-mismatched certs. TLS is not disabled, even for `localhost` (which is forbidden by §9.13 anyway). No custom `TrustManager` or `HostnameVerifier`.
18. **Secrets in error messages and logs** — `DeliveryException`, GraphQL errors, and log statements must never include `webhookSecret`, raw `apiKey`, or the full `slackWebhookUrl` (Slack URLs are bearer-token-equivalent). Channel error messages may include HTTP status, first 200 chars of the response body (which Slack and most webhook endpoints make safe to surface), and a redacted URL (`https://hooks.slack.com/services/...wxyz`). A central `Redact` utility enforces this in one place.

---

## 10. Build & test

### Build

```bash
mvn clean install sonar:sonar    # full build + SonarQube scan
yarn build                        # frontend only
yarn lint                         # ESLint
```

Node `v22.6.0`, Yarn `1.22.21` (classic, `nodeLinker: node-modules`). SonarQube project key: `org.jahia.community:jahia-community-centralcsp`.

### Cypress tests

Layout matches `securitytxt/tests/` exactly. The test container set must include a **mailpit** service (as `jcr-account-creation-notification` does) so the digest job can be asserted end-to-end. A **WireMock** sidecar (or static fixtures) provides a mocked CentralCSP API so tests are hermetic — the module's `apiBaseUrl` is overridable via an OSGi config property `org.jahia.community.centralcsp.apiBaseUrl` purely for tests.

Required Cypress scenarios:

| File | Scope |
|---|---|
| `01-settingsRoundTrip.cy.ts` | Save settings via mutation; read back; assert masked API key + applicationId persisted |
| `02-permissions.cy.ts` | Non-admin user (`editor` role) calling any query/mutation gets `AccessDeniedException`; admin succeeds |
| `03-applicationPicker.cy.ts` | After Save, `centralCspWorkspaces` then `centralCspApplications` returns mocked fixtures; selecting an app persists `applicationId`+`applicationName` |
| `04-violationsListPagination.cy.ts` | `centralCspViolations` returns page 1 + `nextCursor`; passing cursor as `after` returns page 2; final page has no `nextCursor` |
| `05-digestDryRun.cy.ts` | `sendCentralCspTestDigest` triggers a mail captured by mailpit; body contains escaped violation data; cursor NOT advanced; `[TEST]` subject prefix present |
| `06-channelsCrud.cy.ts` | Enable/disable webhook + Slack via mutation; secrets (`webhookSecret`, `slackWebhookUrl`) are masked on read (`hasWebhookSecret=true`, `slackWebhookUrlMask` set; raw values never returned); per-field validation rejects `http://` and non-`https://hooks.slack.com/services/` Slack URLs with `WEBHOOK_URL_NOT_ALLOWED` |
| `07-webhookDelivery.cy.ts` | Configure a WireMock target as `webhookUrl`; run digest; WireMock receives `POST` with `Content-Type: application/json`, `X-CentralCSP-Event: digest`, `X-CentralCSP-Signature: sha256=<hex>` (HMAC verified in the test using the configured secret), and the documented JSON body; cursor advances |
| `08-slackDelivery.cy.ts` | Configure WireMock-as-Slack at `https://hooks.slack.com/services/...` (mapped via test override); run digest; WireMock receives the Block Kit payload (header + summary section + up to 10 violation sections + overflow context block); cursor advances |
| `09-channelFailureIsolation.cy.ts` | Webhook target returns 500 while email + Slack succeed; `lastDigestStatus` is `partial`; cursor advances (per §8 rule); `channelStatuses[webhook].lastStatus = failure` with a redacted error; `channelStatuses[email].lastStatus = success` |
| `10-ssrfRejection.cy.ts` | `updateCentralCspSettings` with `webhookUrl: "http://127.0.0.1/admin"` rejects with GraphQL error `WEBHOOK_URL_NOT_ALLOWED`; settings NOT persisted; same for `http://localhost`, `http://169.254.169.254`, and `https://foo.local` |
| `11-apiKeyProbeOnSave.cy.ts` | Configure WireMock to return 401 on `GET /workspaces`; call `updateCentralCspSettings` with a new `apiKey`; mutation rejects with GraphQL error `INVALID_API_KEY`; verify NO field was persisted (existing `apiKeyMasked` unchanged); then configure WireMock to return 200 and verify the same mutation succeeds with `apiKeyValidationStatus=OK`; finally configure WireMock to time out and verify `apiKeyValidationStatus=UNREACHABLE` with the save succeeding |

`assets/provisioning.yml` installs `graphql-dxm-provider` + `siteSettings` + the module JAR + an OSGi config setting `apiBaseUrl=http://wiremock:8080` for tests.

---

## 11. Out of scope for v1

- Editing CentralCSP alert rules or channels (read-only relationship in v1).
- The `POST /scanner/scan` endpoint and any scanner UI.
- The `/applications/{id}/policies` and `/script-inventory` endpoints (no UI; future "Inventory" tab).
- Per-violation acknowledgement / dismissal workflow.
- More than one CentralCSP application per Jahia site (one `applicationId` per site; multi-app would need a sub-node per binding).
- At-rest encryption of the API key (filed as P2 follow-up).
- Real-time push from CentralCSP to Jahia (no webhook ingestion).
- Aggregated cross-site dashboards (the digest is strictly per-site).
- Localization of the email body beyond en/fr.
- **Microsoft Teams** delivery channel (out of scope for v1; v1 ships Email + Webhook + Slack).
- **PagerDuty / Opsgenie** native integrations (admins can route via the generic Webhook channel).
- **Webhook payload format negotiation** (only `version: 1` shipped in v1).
- **HMAC algorithm negotiation** (fixed at SHA-256 in v1).
- **Per-channel retry inside a tick** — recovery is via the next scheduled tick only.

---

## 12. Resolved decisions & remaining open questions

### 12.1 Resolved decisions (2026-05-20, by fbourasse@jahia.com)

| # | Question (v1 spec) | Decision |
|---|---|---|
| 1 | **Multi-recipient digests** — single vs. comma-separated list. | **Multiple recipients.** Modeled as a JCR multi-valued `String[]` property `digestRecipients` (renamed from singular `digestRecipient`). GraphQL: `[String!]!`. UI: chip input with per-chip RFC 5322 validation. See §4 (storage choice + justification), §6.5.4 (email channel), §7 (chip input), §7.6 (accessibility). |
| 2 | **API key validation on Save** — probe before persisting? | **Yes.** `updateCentralCspSettings` performs a `GET /workspaces` probe when `apiKey` is supplied; 401/403 → `INVALID_API_KEY` typed error, nothing persisted; 5xx/network → persist with `apiKeyValidationStatus=UNREACHABLE` warning; 200 → persist with `apiKeyValidationStatus=OK`. See §4 (`apiKeyValidationStatus` property), §6.6 (mutation behavior), §7 (validation pill UX). |
| 3 | **Minimum digest interval** — 15 min vs. 5 min. | **Kept at 15 min.** No change from v1 (§8). |
| 4 | **Notification channels** — email-only, or also webhook/Slack/Teams? | **Email + Webhook + Slack in v1.** Each independently enableable per site, all fed by the same `DigestPayload`. Teams, PagerDuty, Opsgenie deferred to a later version (§11). See §1, §4 (CND), §5 (secret handling for `webhookSecret` and `slackWebhookUrl`), §6.5 (channel abstraction), §6.6 (mutation/types), §7 (collapsible cards), §8 (dispatcher rules), §9 (SSRF/HMAC/TLS), §10 (Cypress 06–11). |

Pre-existing v1 open questions 5 (site administrator email resolution) and 6 (License/SECURITY.md content) remain unresolved and are restated in §12.2.

### 12.2 Open questions (post-v2)

1. **Site administrator email resolution** — there is no single canonical "site administrator" in Jahia; we pick the first user with `siteAdmin` permission alphabetically. Is that acceptable, or should the default fall back directly to `MailService.defaultRecipient()`?
2. **License / SECURITY.md content** — copy verbatim from `securitytxt` or substitute with Jahia Community's current standard files?
3. **Slack max-rows configurability** — currently fixed at 10 violation rows per Slack digest (rest folded into a `+ N more` overflow context block). Should this be (a) globally configured via OSGi property, (b) per-site configurable via a new `slackMaxRows` JCR property, or (c) kept hardcoded for v1? Recommendation: keep hardcoded for v1; revisit after first user feedback.
