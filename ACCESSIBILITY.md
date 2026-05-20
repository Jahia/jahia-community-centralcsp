# CentralCSP Connector — Accessibility Requirements (pre-flight)

**Audience:** the frontend sub-agent implementing `src/javascript/CentralCsp/`.
**Status:** prescriptive. Treat as a hard contract; deviations require an explicit `ACCESSIBILITY CONFLICT` note in the PR.
**Reference implementation to mirror:** `examples/securitytxt/src/javascript/SecurityTxt/SecurityTxtSettings.jsx` (live-region pattern, `aria-invalid` / `aria-describedby`, focus-to-first-error, `document.title` per-siteKey).

## 1. Target conformance

- **WCAG 2.2 Level AA** across both tabs. Non-negotiable.
- **2.4.13 Focus Appearance** (AAA in 2.1, AA in 2.2) — focus ring ≥ 2 px solid, contrast ≥ 3:1 against adjacent colours.
- **2.4.11 Focus Not Obscured (Minimum)** — sticky page headers/footers must not hide the focused control. If a sticky bar is added, add scroll-padding to the panel.
- **Stretch (AAA, attempt where cheap):** 1.4.6 Contrast Enhanced (7:1) on the validation pill text; 2.5.5 Target Size 44×44 CSS px on chip remove buttons and "Load more".

## 2. Tab pattern decision: ARIA `tablist`

**Decision:** use Moonstone `<Tabs>` (it already implements `role="tablist"` / `role="tab"` / `role="tabpanel"` with arrow-key/Home/End semantics). Persist active tab in the URL via `?tab=settings|violations`. Use `useSearchParams` (or equivalent) so that the active tab is the **single source of truth** read on render — do not duplicate it in state.

**Rationale (1 line):** both panels share the same route key, permission and parent layout (§7.2 of SPEC); a real tablist gives keyboard users a standard AT-recognised pattern without forcing route remounts.

**Keyboard contract (Moonstone Tabs already provides; verify don't reinvent):**
- `ArrowLeft`/`ArrowRight` move tab focus (roving tabindex; only the active tab is `tabindex=0`).
- `Home` / `End` jump to first/last tab.
- `Enter` / `Space` activates focused tab (manual activation preferred over auto — avoids unwanted network calls when arrowing through).
- Each `tab` has `aria-controls="<panelId>"` and `aria-selected="true|false"`; matching `tabpanel` has `aria-labelledby="<tabId>"` and `tabindex="-1"`.

**Focus on tab change:** move focus to the panel's `<h2>` (rendered with `tabindex="-1"`) — mirror M-07 pattern from `SecurityTxtSettings`. Do **not** scroll-jump; rely on focus to scroll.

## 3. Page structure

- One `<h1>` at the Jahia admin shell level (already provided). Module renders `<h2>` per tab panel ("Settings — {siteKey}" / "Violations — {siteKey}"). No `<h1>` inside the module.
- Heading hierarchy: h2 panel title → h3 section ("API access", "Schedule", "Channels", "Diagnostics") → h4 per channel card.
- `document.title` updated on mount and cleared on unmount, per siteKey (mirror lines 79–85 of the reference).
- `lang` inherited from Jahia shell; do not set `lang` on the module root.

## 4. Component-by-component requirements

### 4.1 Tab bar

| Aspect | Requirement |
|---|---|
| Component | Moonstone `<Tabs>` |
| Names | `t('tab.settings')`, `t('tab.violations')`. No emoji-only labels. |
| URL sync | `?tab=settings|violations`; default to `settings`. Updating tab pushes/replaces the query param (use `replace` to avoid history pollution). |
| Focus on switch | Focus the new panel's `<h2 tabindex="-1">`. |
| Loading on tab switch | Settings panel is rendered immediately from cache; Violations runs its query lazily on first activation. Don't render skeletons inside the inactive panel. |

### 4.2 API key field

| Aspect | Requirement |
|---|---|
| Component | Moonstone `<Input type="password">` wrapped in `<Field label={t('label.apiKey')} id="ccsp-apiKey">` |
| Two states | (a) no key set yet → input visible, required; (b) key set → render a read-only line "API key set — ending in `****1234`" + Moonstone `<Button label={t('label.replaceApiKey')}>` that swaps to the input and moves focus to it. |
| Accessible name | Comes from the `<Field label>`. Do NOT put the masked value in `aria-label`. |
| Required | `aria-required="true"` when no key set. |
| Error | `id="ccsp-apiKey-error"`, input gets `aria-invalid="true"` + `aria-describedby="ccsp-apiKey-error"`. |
| Autocomplete | `autoComplete="off"` (per spec — secret). |
| Clear button | Distinct `<Button label={t('label.clearApiKey')}>`; on success, focus moves back to the (re-shown) password input. |
| Live announcement | When state flips set→unset or unset→set, append a message to the polite live region (`t('apiKey.replacedAnnounce')`). |

### 4.3 Validation status pill

| Aspect | Requirement |
|---|---|
| Markup | `<span role="status" id="ccsp-apiKey-validation">` containing an icon (`aria-hidden="true"`) + visible text. |
| Status values | `UNVALIDATED` → "Not yet validated", `OK` → "Validated", `UNAUTHORIZED` → "Unauthorized — key rejected", `UNREACHABLE` → "Unreachable — API not responding". All from i18n; never compose substrings. |
| Non-colour conveyance | Icon shape differs per state (check/cross/warning/dash). Colour is supplementary. |
| Update | On `apiKeyValidationStatus` change the text inside `role="status"` updates → AT announces politely. Don't toggle `role` after mount (mirror C-01 comment in reference). |
| Linked to field | API key input has `aria-describedby="ccsp-apiKey-validation ccsp-apiKey-error"` (space-separated when both present). |

### 4.4 Workspace / Application dropdowns (cascading)

| Aspect | Requirement |
|---|---|
| Component | Moonstone `<Dropdown>` inside `<Field label id>`. |
| Disabled state | Workspace dropdown is disabled until `hasApiKey && apiKeyValidationStatus === 'OK'`. Disabled with `aria-disabled="true"` and a `<span id="ccsp-workspace-hint">` describedby explaining "Save a valid API key first". |
| Loading | While `centralCspWorkspaces` is loading, dropdown shows "Loading workspaces…" and is `aria-busy="true"`. |
| Cascade | Selecting a workspace clears Application and triggers `centralCspApplications`. Announce "Applications loaded — N items" via the polite live region. |
| Required | `aria-required="true"` on Application. |
| Keyboard | Inherits Moonstone (Up/Down navigates options, Enter selects, Esc closes). Verify Moonstone does not trap focus inside the listbox. |

### 4.5 Cron expression input + human interpretation

| Aspect | Requirement |
|---|---|
| Component | Moonstone `<Input>` in `<Field>`; `id="ccsp-cron"`. |
| Required | `aria-required="true"`. |
| Hint | Below the input, render a `<span id="ccsp-cron-hint">` with the live-parsed human interpretation ("Every day at 08:00"). Wire `aria-describedby="ccsp-cron-hint ccsp-cron-error"`. |
| Error mapping | Server `INVALID_CRON` → `t('errors.cron.invalid')` rendered in `#ccsp-cron-error` with `aria-invalid="true"`. |
| Live region | The hint MUST be in a `aria-live="polite"` region (it changes as the user types) — but throttle updates to ≥ 500 ms to avoid spammy announcements. |

### 4.6 Collapsible channel cards (Email / Webhook / Slack)

Each card uses the **disclosure pattern** strictly:

```jsx
<section aria-labelledby="ccsp-channel-email-heading">
  <h3 id="ccsp-channel-email-heading">
    <button
      type="button"
      aria-expanded="true|false"
      aria-controls="ccsp-channel-email-panel"
    >
      {t('label.channel.email')}
      <ChevronIcon aria-hidden="true" />
    </button>
  </h3>
  <Toggle  /* enable/disable channel — SIBLING of the disclosure button, NEVER nested */ />
  <div id="ccsp-channel-email-panel" role="region" hidden={!expanded}>
    ...
  </div>
</section>
```

Rules:
- The disclosure button's accessible name is **only** the channel name (the toggle is a separate control).
- Use the `hidden` attribute on the panel when collapsed — not just `display:none` — so AT removes inner controls from the tree.
- Transition on expand/collapse must check `prefers-reduced-motion: reduce` and skip animation in that case.
- Per-channel status badge sits in the header next to the disclosure button, OUTSIDE it (not part of the button label).

### 4.7 Per-channel enable toggle

| Aspect | Requirement |
|---|---|
| Component | Moonstone `<Toggle>` (or `<input type="checkbox">` styled as switch). |
| Role | `role="switch"` (Moonstone Toggle handles this). |
| Name | Comes from a sibling `<label for="ccsp-{channel}-enabled">`. Avoid `aria-label`. |
| State | `aria-checked` reflects boolean; flip on Space. |
| Side-effect | Enabling a channel does NOT auto-expand the card. Disabling does NOT collapse it (preserves user intent). Announce state via polite live region: "Email channel enabled". |

### 4.8 Email card — recipients chip input

This is the most accessibility-load-bearing widget in the module. Full spec:

| Aspect | Requirement |
|---|---|
| Container | A `<div role="group" aria-labelledby="ccsp-recipients-label" aria-describedby="ccsp-recipients-hint ccsp-recipients-error">`. |
| Label | `<label id="ccsp-recipients-label" for="ccsp-recipients-input">{t('label.digestRecipients')}</label>`. |
| Input | `<input id="ccsp-recipients-input" type="email" autoComplete="off" inputMode="email" aria-invalid={hasInputError}>`. Single-line. |
| Chip list | `<ul role="list" aria-labelledby="ccsp-recipients-label">`; each chip is `<li>` containing a `<button type="button" aria-label="{email}, remove recipient">×</button>` + visible text. Chip itself is **not** a button; the remove control is. |
| Commit | `Enter`, `,` (comma), `;` (semicolon) and blur commit current input as a chip, after RFC 5322 validation. |
| Delete | Backspace on EMPTY input removes the last chip and moves focus to the remove-button of the previous chip if any, else stays on input. |
| Navigate chips | `ArrowLeft`/`ArrowRight` from input move focus into the chip list (focus the chip's remove button); arrow keys within the list move between chips. `ArrowRight` past the last chip returns focus to the input. |
| Remove button visible | Always visible (not icon-only). Either visible "Remove" text OR an icon button with `aria-label={t('label.removeRecipient', {email})}`. Minimum 24×24 CSS px target (44×44 preferred). |
| Live announcement | Single polite live region for the field: "{email} added", "{email} removed", "Invalid email: {value}". Use the same region for all chip events; clear it between events to force re-announcement. |
| Invalid input | Show the error in `#ccsp-recipients-error` (`role="alert"` not needed — `aria-describedby` + change of live region text suffices). Focus stays on the input. |
| Duplicates | Reject duplicates with a non-blocking announcement "{email} already added"; focus stays on input. |
| Empty state | When the list is empty, render `<span id="ccsp-recipients-hint">` showing `effectiveRecipients` as a fallback hint ("If empty, digest goes to {fallback}"); pluralise correctly. |

### 4.9 Webhook card

| Element | Requirement |
|---|---|
| `webhookUrl` | `<Input type="url" inputMode="url" autoComplete="off">` in `<Field>`. `aria-describedby` points at a static hint "HTTPS only — no private IPs (SSRF policy)". |
| `webhookSecret` | `<Input type="password" autoComplete="off">`. Same masked-write-only pattern as API key. When set, render "Webhook secret set — press Replace to change" + `<Button label={t('label.replaceWebhookSecret')}>`. After Replace, focus moves to the new password input. |
| Send test | `<Button label={t('label.sendTest')}>`. On click → calls `sendCentralCspTestDigest({channels:['webhook']})`. While in-flight, button text changes to `t('label.sending')`, `aria-busy="true"`, `disabled`. On response, the per-channel badge updates AND a polite live region announces `t('test.webhook.{success|failed}')`. |
| Status badge | Three label states "OK" / "Failed" / "Never run"; never colour-only. Icon `aria-hidden="true"`. |

### 4.10 Slack card

Same as Webhook except:
- The Slack URL field is treated as a **secret** (`type="password"`); apply the "Replace" pattern.
- Hint text: "Must start with `https://hooks.slack.com/services/`" — this is a static hint, in `aria-describedby`.

### 4.11 Save / Cancel / global form actions

- Real `<button type="button">` via Moonstone `<Button>`. Never `<div role="button">`.
- Order: Save (primary) → Cancel (secondary) → Send test digest (ghost, all enabled channels) → Reset cursor (ghost, dangerous; needs confirmation modal — out of scope here, flag to `modal-specialist` if added).
- While saving: `isDisabled` on Save AND Cancel, button label flips to `t('label.saving')`, polite live region clears then receives `t('success.update')` on resolution.
- On client-side validation failure, focus the **first** field with an error (mirror lines 149–171 of the reference). Order of priority: API key → cron → workspace → application → recipients → webhook URL → slack URL.

### 4.12 Live regions (fixed roles, mounted always)

Mirror exactly the C-01 pattern from `SecurityTxtSettings.jsx`:

```jsx
<div role="status" aria-live="polite" aria-atomic="true" className={styles.ccsp_sr_only}>
  {politeMessage}
</div>
<div role="alert" aria-live="assertive" aria-atomic="true" className={styles.ccsp_sr_only}>
  {assertiveMessage}
</div>
```

Rules:
- These two nodes are present from first render, never conditionally rendered.
- Roles MUST NOT change after mount.
- Polite region carries: save success, cancel, channel test success, chip add/remove, "Applications loaded — N items".
- Assertive region carries: save error, channel test failure, blocking validation errors (`INVALID_API_KEY`).
- Clear the region before writing a new message of the same value so AT re-announces.

## 5. Server error → field mapping

The frontend MUST inspect `error.graphQLErrors[*].extensions.code` and react per the table. `INTERNAL_ERROR` and any unmapped code go to the assertive live region; everything else focuses a field.

| `extensions.code` | User message (i18n key) | Focus target | Live region |
|---|---|---|---|
| `INVALID_API_KEY` | `errors.apiKey.invalid` | `#ccsp-apiKey` (after Replace flow if needed) | assertive |
| `WEBHOOK_URL_NOT_ALLOWED` (`channel=webhook`) | `errors.webhookUrl.notAllowed` | `#ccsp-webhookUrl` | assertive |
| `WEBHOOK_URL_NOT_ALLOWED` (`channel=slack`) | `errors.slackWebhookUrl.notAllowed` | `#ccsp-slackWebhookUrl` | assertive |
| `INVALID_CRON` | `errors.cron.invalid` | `#ccsp-cron` | assertive |
| `INVALID_RECIPIENT` | `errors.recipients.invalid` (include offending email if returned in `extensions.value`) | `#ccsp-recipients-input` | assertive |
| `ACCESS_DENIED` | `errors.permission.denied` | (none — render in-place page-level alert) | assertive |
| `INTERNAL_ERROR` (and default) | `errors.update.failed` | (none — page-level alert) | assertive |

Each mapped field gets `aria-invalid="true"` + `aria-describedby` pointing at the rendered error span; clear the flag when the user edits the field.

## 6. Violations table

### 6.1 Structure (semantic HTML)

```html
<table aria-labelledby="ccsp-violations-caption" aria-rowcount="{totalKnownRows}">
  <caption id="ccsp-violations-caption" class="ccsp_sr_only">
    {t('violations.tableCaption', { siteKey, app })}
  </caption>
  <thead>
    <tr>
      <th scope="col"><SortButton column="createdAt" /></th>
      <th scope="col">{t('violations.col.directive')}</th>
      <th scope="col">{t('violations.col.blockedURI')}</th>
      <th scope="col">{t('violations.col.documentURI')}</th>
      <th scope="col">{t('violations.col.browserName')}</th>
    </tr>
  </thead>
  <tbody>...</tbody>
</table>
```

- Use a real `<table>`. If Moonstone provides a `<Table>` that renders semantic `<table>` markup, prefer it; if it renders ARIA grid markup (`role="grid"`) verify with `aria-specialist` before shipping.
- `<caption>` visually hidden via the `ccsp_sr_only` class — already used in the reference module.
- `aria-rowcount` reflects total rows known so far (rows already loaded). Each `<tr>` in `<tbody>` gets `aria-rowindex={2 + i}` (1 is the header row).
- Cell content is plain text; URLs render as text only (per §9.3 of SPEC — never `dangerouslySetInnerHTML`). Long URIs use CSS `overflow-wrap: anywhere`, never `overflow: hidden` without a tooltip.

### 6.2 Sortable columns (server-side cursor pagination caveat)

Only the `createdAt` column is sortable in v1 (since the API uses cursor-by-createdAt). Mark the sortable header with a `<button>` inside `<th>`:

```html
<th scope="col" aria-sort="descending">
  <button type="button" onClick={toggleSort}>
    {t('violations.col.createdAt')} <SortIcon aria-hidden="true" />
  </button>
</th>
```

- `aria-sort` is on the `<th>`, takes values `ascending` / `descending` / `none` (default `none` for non-sortable columns).
- Other columns: do not put a button in `<th>` (purely decorative header).

### 6.3 Pagination — "Load more" (decision)

**Decision:** "Load more" button, NOT numbered pagination. Justification: the backend exposes a `nextCursor` (one-way), not a total count or random-access offsets — numbered pages would lie about reachability.

Requirements:
- Real `<button type="button">` below the table, label `t('violations.loadMore')`. When loading, label flips to `t('violations.loading')`, button `isDisabled` + `aria-busy="true"`.
- After new rows arrive: append rows to `<tbody>`, update `aria-rowcount`, then move focus to the first newly-appended row's first cell (`tabindex="-1"` on that `<td>` then `.focus()`).
- Announce via polite live region: `t('violations.loaded', {count})` — "12 more violations loaded, 24 total".
- When `nextCursor` is null, hide the button and announce `t('violations.endOfList')` once.

### 6.4 Empty state

When `centralCspViolations` returns 0 rows AND the site is unconfigured (`hasApiKey === false` OR `applicationId === null`):

```html
<div role="region" aria-labelledby="ccsp-empty-heading">
  <h3 id="ccsp-empty-heading">{t('violations.empty.heading')}</h3>
  <p>{t('violations.empty.body')}</p>
  <button type="button" onClick={goToSettingsTab}>{t('violations.empty.cta')}</button>
</div>
```

When configured but 0 rows: same shape, different copy ("No violations recorded yet"), no CTA.

### 6.5 Loading & error states

- Initial loading: render a `<div role="status">{t('violations.loadingInitial')}</div>` — NOT a bare spinner.
- Query error: render a `role="alert"` block with `t('violations.loadFailed')` plus a `<button>Retry</button>` (re-runs the query).

## 7. Colour, contrast, focus

- All colour decisions defer to Moonstone tokens. Do NOT hardcode hex values for status pills, badges, or borders.
- If a custom colour is unavoidable (e.g. partial-success amber), it must satisfy:
  - Text on background ≥ **4.5:1** (WCAG 1.4.3).
  - Adjacent UI components (badge border vs surface, toggle track vs surface) ≥ **3:1** (WCAG 1.4.11).
  - Focus indicator ≥ **3:1** vs the unfocused background, ≥ **2 px** thick, fully encloses the control (WCAG 2.4.13).
- **Status colour** is never the sole carrier of meaning — always pair with icon + text (see §4.3, §4.9, §6.4).
- Test against the Moonstone "light" theme; if the project ships dark mode, contrast must hold there too (consult `contrast-master` before introducing dark mode CSS).

## 8. Reduced motion

- Card expand/collapse, status-pill fade-in, "Load more" row-insert animation: all must respect `@media (prefers-reduced-motion: reduce)`. SCSS pattern:

```scss
.ccsp_card_panel { transition: max-height 200ms ease; }
@media (prefers-reduced-motion: reduce) {
  .ccsp_card_panel { transition: none; }
}
```

- No auto-refresh polling on the Violations tab (per SPEC §7.6 #11) — refresh is user-initiated.

## 9. i18n & language

- All UI copy goes through `useTranslation('centralcsp')` (react-i18next, matches `securitytxt`). No hardcoded English strings in JSX.
- Compose plural messages with i18next `{count}` interpolation; do not concatenate sentence fragments — that breaks RTL and breaks French agreement.
- Recipients' email addresses: render as-is; do NOT lowercase (servers may treat local-part as case-sensitive). For announcements, read the address character by character is the AT's responsibility — do not insert `​`.
- Page `lang` attribute is set by the Jahia shell; do not override.
- `document.title` set per siteKey, mirror lines 79–85 of the reference; format `"CentralCSP — {siteKey} — Jahia Administration"`.

## 10. External links (if any)

Any `target="_blank"` link gets:
- `rel="noreferrer"` (also `noopener` for older browsers).
- A visually-hidden `<span class="ccsp_sr_only">{t('label.opensInNewTab')}</span>` inside the link.

Mirror reference lines 243–246.

## 11. Testing checklist for the implementer

### 11.1 Automated

- Add `@axe-core/react` in dev only (do NOT ship in the production bundle):

```js
if (process.env.NODE_ENV !== 'production') {
  import('@axe-core/react').then(({default: axe}) => axe(React, ReactDOM, 1000));
}
```

- Run axe on each tab after every state change to a new screen. **Zero `serious` or `critical` violations.** `moderate` requires a written justification in the PR.

### 11.2 Keyboard-only walkthrough (must pass before ship)

Settings save path:
1. Land on `/jahia/administration/{siteKey}/centralcsp`. Tab should focus skip-link (provided by Jahia shell) → first tab → Settings panel heading.
2. Arrow-right onto Violations tab; arrow-left back. Verify `aria-selected` flips and panel content changes.
3. Tab into API key input. Type a key. Tab to Save. Press Enter.
4. After save resolves, focus should NOT jump unexpectedly; polite region announces success.
5. Tab to Workspace dropdown. Open with Space; arrow-down to a workspace; Enter to select.
6. Tab to Application dropdown; verify it became enabled and a polite announcement ("Applications loaded — N") fired.
7. Tab to cron field. Clear, type bad cron. Tab away. Tab to Save. Submit. Focus MUST land on cron input with `aria-invalid="true"`.
8. Fix cron. Tab to Email channel disclosure button. Press Enter to expand. Tab into recipients input.
9. Type `alice@example.com`, press Enter. Polite region announces "added". Press Backspace. Polite region announces "removed".
10. Type `not-an-email`, press Enter. Input keeps focus; assertive region announces invalid; `aria-invalid="true"`.
11. Tab to Webhook card; expand; tab through URL, Replace-secret, Send test.
12. Tab to Save. Submit. Confirm success.

Violations load-more path:
13. Switch to Violations tab via arrow keys; Enter. Focus lands on panel heading.
14. Tab to first sortable header button. Press Enter to flip sort; verify `aria-sort` flips and rows reload; first new row gets focus.
15. Tab to "Load more"; Enter. After response, focus is on first newly-loaded row; polite region announces row count.

### 11.3 Screen-reader spot checks

- **NVDA + Firefox (Windows):** tab switch announces "Settings, tab selected, 1 of 2"; chip add/remove announces; validation pill announces; channel card expand announces "expanded"/"collapsed".
- **VoiceOver + Safari (macOS):** same set, paying attention to live-region double-announce bugs (clear region between events).
- **VoiceOver + Chrome (macOS):** verify `aria-sort` is read on the sortable header.

### 11.4 Manual visual checks

- Zoom to 200% (WCAG 1.4.4): no horizontal scroll on Settings panel up to ~320 CSS px width.
- Zoom text only to 200% (WCAG 1.4.10 reflow): table cells wrap or scroll horizontally only within the table region — not the whole page.
- Force-Colors mode (Windows High Contrast): all focus rings, status icons, and disabled states remain perceivable.

## 12. Specialists to consult mid-build

The frontend implementer **must** delegate to these mid-build:

- `forms-specialist` — review the Settings form as a whole once the chip input + masked fields are in place, before merging.
- `tables-data-specialist` — review the Violations table markup (caption, scope, aria-rowindex, sort button placement, load-more focus behaviour) before merging.
- `live-region-controller` — review the two-region pattern + chip input announcements + cron-hint debouncing.
- `contrast-master` — review **only** if a non-Moonstone colour is introduced (custom badge background, focus ring override). Otherwise skip.
- `modal-specialist` — if a confirmation modal is added for "Reset cursor" or "Clear API key", review focus trap + restore.
- `aria-specialist` — review the disclosure pattern on channel cards and the chip input's group/list semantics.
- `keyboard-navigator` — final walkthrough before merge.

Pre-consultation already performed by accessibility-lead during this pre-flight review:
- Reviewed `SecurityTxtSettings.jsx` and confirmed the live-region / error-association / focus-on-error pattern is the canonical pattern for this codebase. Mirror it.
- No specialist delegated yet — kept the pre-flight scope tight; the implementer triggers each specialist as the matching component lands.

## 13. Out of scope for this pre-flight

- Mobile-app accessibility (no mobile target).
- PDF / Office document accessibility (none rendered).
- Cypress assertions for accessibility (the existing Cypress tests in §10 of SPEC focus on functional behaviour; add `cy.injectAxe()` + `cy.checkA11y()` as a follow-up if the team agrees).
