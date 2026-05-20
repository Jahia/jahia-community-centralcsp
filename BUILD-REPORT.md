# Build Report — jahia-community-centralcsp

## Status
- **Final build status:** SUCCESS
- **Build duration:** ~28s (after caches warm); first run with downloads ~45s
- **Sonar analysis:** SUCCESS — see https://sonarqube.jahia.com/dashboard?id=org.jahia.community%3Ajahia-community-centralcsp

## Compile errors hit and fixes
1. **POM unreadable:** `jackson-databind` and `commons-lang3` declared without `<version>` and the parent POM `org.jahia.modules:jahia-modules:8.2.2.1` is not available locally (only 8.2.2.0-SNAPSHOT in repo) so dependencyManagement could not resolve them. Fix: pinned explicit versions (`jackson-databind 2.17.2`, `commons-lang3 3.14.0`).
2. **`org.quartz.DisallowConcurrentExecution` not found:** the `org.quartz` package was only available transitively at the wrong major version. Fix: added explicit `org.quartz-scheduler:quartz:2.3.2` (`provided` scope) so compile-time API matches the runtime range declared in `<import-package>` (`org.quartz;version="[2.0,3)"`).
3. **Transitive `c3p0` resolution failure** from quartz 2.3.2 (needs enterprise Nexus, unavailable). Fix: excluded `com.mchange:c3p0` and `com.mchange:mchange-commons-java` from the quartz dependency — they are runtime-only and not needed for compile.
4. **`CentralCspDigestScheduler` used Quartz 1.x API** (`new JobDetail(...)`, `getJobNames`, `deleteJob(name, group)`). This was a real backend bug — the rest of the codebase targets Quartz 2.x. Fix: migrated to Quartz 2 fluent API (`JobBuilder.newJob`, `TriggerBuilder.newTrigger`, `CronScheduleBuilder.cronSchedule`, `JobKey`, `TriggerKey`, `GroupMatcher.jobGroupEquals`).
5. **Sonar scanner refused to run** (`Not inside a Git work tree`). Fix: initialized a local git repo with an initial commit so the SCM publisher could resolve a revision ID.

## Backend code changes
- `src/main/java/org/jahia/community/centralcsp/digest/CentralCspDigestScheduler.java` — full Quartz 2 API migration. Behaviorally identical (same job name/group/cron/data-map semantics); only API surface changed.
- `pom.xml` — added explicit versions for jackson-databind/commons-lang3 and added quartz 2.3.2 (provided) with c3p0 exclusions.

## SonarQube
- **Quality gate status:** `NONE` (no gate is bound to this freshly-created project on https://sonarqube.jahia.com). MCP `get_project_quality_gate_status` returns `{"status":"NONE","conditions":[]}`.
- **Open issues:** `0` (per `search_sonar_issues_in_projects`, both with and without status filter; the server finished processing the analysis report — task `262e0412-871c-4028-82ad-2b5d210a230e`).
- **Deferred issues:** none. No `// SONAR-DEFERRED` markers added.
- Note: this is a brand-new project key in SonarQube; the absence of a quality gate result is expected. A subsequent run with a bound gate (e.g. "Sonar way") may surface new issues — none are visible to this builder.

## Frontend
- `yarn install` produced a fresh `yarn.lock` (none existed); webpack `build:production` succeeded, emitting `centralcsp.bundle.js` (4.49 KiB), `remoteEntry.js` (6.97 KiB), and chunk `347.jahia.e01287.js` (66 KiB). Output naming matches the securitytxt convention as expected.

## Artifacts
- `target/jahia-community-centralcsp-1.0.0-SNAPSHOT.jar`
- Installed into local Maven repo under `org.jahia.community:jahia-community-centralcsp:1.0.0-SNAPSHOT`.
- `build.log` at module root (full stdout/stderr capture).
