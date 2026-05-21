package org.jahia.community.centralcsp.digest;

import org.apache.commons.lang3.StringUtils;
import org.jahia.community.centralcsp.CentralCspConstants;
import org.jahia.community.centralcsp.client.CentralCspClient;
import org.jahia.community.centralcsp.client.CentralCspException;
import org.jahia.community.centralcsp.client.dto.CspViolation;
import org.jahia.community.centralcsp.client.dto.CspViolationPage;
import org.jahia.community.centralcsp.notification.DigestPayload;
import org.jahia.community.centralcsp.notification.NotificationDispatcher;
import org.jahia.community.centralcsp.service.CentralCspSettingsService;
import org.jahia.community.centralcsp.service.model.SiteSettings;
import org.jahia.osgi.BundleUtils;
import org.jahia.services.scheduler.BackgroundJob;
import org.quartz.JobDataMap;
import org.quartz.JobExecutionContext;
import org.quartz.StatefulJob;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

// Quartz 1.x: implement StatefulJob to prevent concurrent execution of the same job
// (Quartz 2 @DisallowConcurrentExecution is not available in 1.8.6).
public class CentralCspDigestJob extends BackgroundJob implements StatefulJob {

    private static final Logger LOGGER = LoggerFactory.getLogger(CentralCspDigestJob.class);

    public static final String DATA_TARGET_CHANNELS = "targetChannels";
    public static final String DATA_TEST_MODE = "testMode";

    @Override
    public void executeJahiaJob(JobExecutionContext context) throws Exception {
        JobDataMap data = context.getMergedJobDataMap();
        String siteKey = data.getString(CentralCspConstants.JOB_DATA_SITE_KEY);
        if (StringUtils.isBlank(siteKey)) {
            LOGGER.warn("CentralCSP digest job invoked without siteKey");
            return;
        }
        boolean testMode = data.containsKey(DATA_TEST_MODE) && data.getBoolean(DATA_TEST_MODE);
        String channelsCsv = data.containsKey(DATA_TARGET_CHANNELS) ? data.getString(DATA_TARGET_CHANNELS) : null;
        Collection<String> targets = StringUtils.isBlank(channelsCsv)
                ? Collections.emptyList()
                : java.util.Arrays.asList(channelsCsv.split(","));

        CentralCspSettingsService settingsService = BundleUtils.getOsgiService(CentralCspSettingsService.class, null);
        CentralCspClient client = BundleUtils.getOsgiService(CentralCspClient.class, null);
        NotificationDispatcher dispatcher = BundleUtils.getOsgiService(NotificationDispatcher.class, null);
        if (settingsService == null || client == null || dispatcher == null) {
            LOGGER.warn("CentralCSP services unavailable; skipping digest for {}", siteKey);
            return;
        }

        runOnce(siteKey, testMode, targets, settingsService, client, dispatcher);
    }

    public static NotificationDispatcher.DigestRunOutcome runOnce(String siteKey, boolean testMode, Collection<String> targets,
                               CentralCspSettingsService settingsService,
                               CentralCspClient client,
                               NotificationDispatcher dispatcher) {
        try {
            SiteSettings s = settingsService.read(siteKey);
            String apiKey = settingsService.readApiKey(siteKey);
            if (StringUtils.isBlank(apiKey) || StringUtils.isBlank(s.getApplicationId())) {
                LOGGER.debug("Site {} missing apiKey or applicationId; skipping digest", siteKey);
                return null;
            }

            // First-run guard: if no cursor, set to now-60s and skip dispatch this tick (unless test).
            if (s.getLastCursor() == null && !testMode) {
                settingsService.advanceCursor(siteKey, Instant.now().minusSeconds(60));
                LOGGER.info("Initialised CentralCSP cursor for site {}; first dispatch on next tick", siteKey);
                return null;
            }

            Instant after = testMode
                    ? Instant.now().minusSeconds(24L * 3600L)
                    : s.getLastCursor();

            // Re-load fresh secrets via systemsession.
            // SiteSettings.apiKey is the system-session-read value too; we already have it.
            // Build a working copy with the secrets attached for channels.
            SiteSettings withSecrets = SiteSettings.builder(siteKey)
                    .apiKey(apiKey)
                    .workspaceId(s.getWorkspaceId())
                    .workspaceName(s.getWorkspaceName())
                    .applicationId(s.getApplicationId())
                    .applicationName(s.getApplicationName())
                    .digestEnabled(s.isDigestEnabled())
                    .digestCronExpression(s.getDigestCronExpression())
                    .digestRecipients(s.getDigestRecipients())
                    .webhookEnabled(s.isWebhookEnabled())
                    .webhookUrl(s.getWebhookUrl())
                    .webhookSecret(settingsService.readWebhookSecret(siteKey))
                    .slackEnabled(s.isSlackEnabled())
                    .slackWebhookUrl(settingsService.readSlackWebhookUrl(siteKey))
                    .apiKeyValidationStatus(s.getApiKeyValidationStatus())
                    .lastCursor(s.getLastCursor())
                    .build();

            CspViolationPage page;
            try {
                page = client.listViolationsSince(apiKey, s.getApplicationId(), after);
            } catch (CentralCspException e) {
                LOGGER.warn("Site {}: CentralCSP fetch failed: kind={}, status={}", siteKey, e.getKind(), e.getHttpStatus());
                if (!testMode) {
                    settingsService.recordDigestRun(siteKey, CentralCspConstants.DIGEST_STATUS_FAILURE,
                            "fetch_" + e.getKind() + (e.getHttpStatus() > 0 ? "_" + e.getHttpStatus() : ""),
                            null);
                    return null;
                }
                // Test mode: synthesise an empty page so the user-triggered "send test" still
                // exercises every configured channel and returns per-channel statuses.
                page = new CspViolationPage();
                page.data = java.util.Collections.emptyList();
            }

            List<CspViolation> violations = page.getData();
            if (violations.isEmpty() && !testMode) {
                settingsService.recordDigestRun(siteKey, CentralCspConstants.DIGEST_STATUS_EMPTY, null, null);
                LOGGER.debug("Site {}: empty CentralCSP page; not dispatching", siteKey);
                return null;
            }

            // Build canonical payload (HTML-escapes at construction).
            DigestPayload.Builder pb = DigestPayload.builder()
                    .siteKey(siteKey)
                    .siteName(siteKey)
                    .applicationId(s.getApplicationId())
                    .applicationName(s.getApplicationName())
                    .windowFrom(after)
                    .windowTo(latest(violations, after))
                    .totalCount(violations.size())
                    .linkBackUrl("/jahia/administration/" + siteKey + "/centralcsp?tab=violations")
                    .test(testMode);
            for (CspViolation v : violations) {
                pb.addViolation(v);
            }
            DigestPayload payload = pb.build();

            NotificationDispatcher.DigestRunOutcome outcome = dispatcher.dispatch(payload, withSecrets, targets);

            List<String> channelStatuses = new ArrayList<>(outcome.getPerChannel().size());
            for (org.jahia.community.centralcsp.notification.DeliveryResult r : outcome.getPerChannel()) {
                channelStatuses.add(NotificationDispatcher.serializeStatus(r));
            }
            String aggregate = outcome.getPerChannel().isEmpty() ? CentralCspConstants.DIGEST_STATUS_EMPTY
                    : outcome.isAllSucceeded() ? CentralCspConstants.DIGEST_STATUS_SUCCESS
                    : outcome.isAnySucceeded() ? CentralCspConstants.DIGEST_STATUS_PARTIAL
                    : CentralCspConstants.DIGEST_STATUS_FAILURE;
            if (!testMode) {
                settingsService.recordDigestRun(siteKey, aggregate, null, channelStatuses);
                // Cursor advancement rule: only if any channel succeeded AND batch non-empty.
                if (outcome.isAnySucceeded() && payload.getTotalCount() > 0) {
                    settingsService.advanceCursor(siteKey, payload.getWindowTo());
                }
            }
            return outcome;
        } catch (Exception e) {
            LOGGER.error("CentralCSP digest run failed for site {}", siteKey, e);
            return null;
        }
    }

    private static Instant latest(List<CspViolation> vios, Instant fallback) {
        Instant best = fallback;
        for (CspViolation v : vios) {
            try {
                if (v.createdAt != null) {
                    Instant i = Instant.parse(v.createdAt);
                    if (best == null || i.isAfter(best)) {
                        best = i;
                    }
                }
            } catch (Exception ignore) {
                // skip unparseable values
            }
        }
        return best == null ? Instant.now() : best;
    }
}
