package org.jahia.community.centralcsp.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;
import graphql.annotations.annotationTypes.GraphQLTypeExtension;
import org.apache.commons.lang3.StringUtils;
import org.jahia.community.centralcsp.CentralCspConstants;
import org.jahia.community.centralcsp.client.CentralCspClient;
import org.jahia.community.centralcsp.client.InvalidApiKeyException;
import org.jahia.community.centralcsp.digest.CentralCspDigestJob;
import org.jahia.community.centralcsp.digest.CentralCspDigestScheduler;
import org.jahia.community.centralcsp.digest.CronValidator;
import org.jahia.community.centralcsp.notification.NotificationDispatcher;
import org.jahia.community.centralcsp.notification.SsrfGuard;
import org.jahia.community.centralcsp.notification.channel.EmailChannel;
import org.jahia.community.centralcsp.service.CentralCspSettingsService;
import org.jahia.community.centralcsp.service.SiteSettingsPatch;
import org.jahia.community.centralcsp.service.model.SiteSettings;
import org.jahia.modules.graphql.provider.dxm.DXGraphQLProvider;
import org.jahia.osgi.BundleUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@GraphQLTypeExtension(DXGraphQLProvider.Mutation.class)
@GraphQLName("CentralCspMutations")
@GraphQLDescription("CentralCSP mutations")
public class CentralCspMutationExtension {

    private static final Logger LOGGER = LoggerFactory.getLogger(CentralCspMutationExtension.class);

    private CentralCspMutationExtension() {
    }

    @SuppressWarnings("java:S107")
    @GraphQLField
    @GraphQLName("updateCentralCspSettings")
    public static GqlCentralCspSettings updateCentralCspSettings(
            @GraphQLName("siteKey") @GraphQLNonNull String siteKey,
            @GraphQLName("apiKey") String apiKey,
            @GraphQLName("workspaceId") String workspaceId,
            @GraphQLName("workspaceName") String workspaceName,
            @GraphQLName("applicationId") String applicationId,
            @GraphQLName("applicationName") String applicationName,
            @GraphQLName("digestEnabled") Boolean digestEnabled,
            @GraphQLName("digestCronExpression") String digestCronExpression,
            @GraphQLName("digestRecipients") List<String> digestRecipients,
            @GraphQLName("webhookEnabled") Boolean webhookEnabled,
            @GraphQLName("webhookUrl") String webhookUrl,
            @GraphQLName("webhookSecret") String webhookSecret,
            @GraphQLName("slackEnabled") Boolean slackEnabled,
            @GraphQLName("slackWebhookUrl") String slackWebhookUrl) {
        try {
            CentralCspPermissions.requireSiteAdmin(siteKey);

            SiteSettingsPatch patch = new SiteSettingsPatch();

            // 1. Cron validation
            if (StringUtils.isNotBlank(digestCronExpression)) {
                try {
                    CronValidator.validate(digestCronExpression);
                } catch (CronValidator.InvalidCronException e) {
                    throw new CentralCspGraphQLException(CentralCspConstants.GQL_ERROR_INVALID_CRON, e.getMessage());
                }
                patch.digestCronExpression = digestCronExpression;
            }

            // 2. Recipients validation
            if (digestRecipients != null) {
                List<String> cleaned = new ArrayList<>(digestRecipients.size());
                for (String r : digestRecipients) {
                    String t = StringUtils.trimToNull(r);
                    if (t == null) continue;
                    if (!EmailChannel.isValidEmail(t)) {
                        throw new CentralCspGraphQLException(CentralCspConstants.GQL_ERROR_INVALID_RECIPIENT,
                                "invalid email");
                    }
                    cleaned.add(t);
                }
                patch.digestRecipients = cleaned;
            }

            // 3. URL validation (SSRF)
            if (StringUtils.isNotBlank(webhookUrl)) {
                try {
                    SsrfGuard.validate(webhookUrl);
                } catch (SsrfGuard.SsrfBlockedException e) {
                    throw new CentralCspGraphQLException(CentralCspConstants.GQL_ERROR_WEBHOOK_URL_NOT_ALLOWED,
                            CentralCspConstants.CHANNEL_WEBHOOK, e.getReason());
                }
                patch.webhookUrl = webhookUrl;
            } else if (webhookUrl != null) {
                patch.webhookUrl = "";
            }
            if (StringUtils.isNotBlank(slackWebhookUrl)) {
                if (!slackWebhookUrl.startsWith(CentralCspConstants.SLACK_WEBHOOK_PREFIX)) {
                    throw new CentralCspGraphQLException(CentralCspConstants.GQL_ERROR_WEBHOOK_URL_NOT_ALLOWED,
                            CentralCspConstants.CHANNEL_SLACK, "slack_prefix");
                }
                try {
                    SsrfGuard.validate(slackWebhookUrl);
                } catch (SsrfGuard.SsrfBlockedException e) {
                    throw new CentralCspGraphQLException(CentralCspConstants.GQL_ERROR_WEBHOOK_URL_NOT_ALLOWED,
                            CentralCspConstants.CHANNEL_SLACK, e.getReason());
                }
            }

            // 4. API key probe (BEFORE any persistence) if a new key is supplied.
            String newValidationStatus = null;
            if (StringUtils.isNotBlank(apiKey)) {
                try {
                    newValidationStatus = client().probe(apiKey);
                } catch (InvalidApiKeyException e) {
                    throw new CentralCspGraphQLException(CentralCspConstants.GQL_ERROR_INVALID_API_KEY,
                            "api_key_rejected");
                }
                patch.apiKey = apiKey;
            }

            // SEC-009: validate workspace/application IDs against an allowlist before persisting.
            if (StringUtils.isNotBlank(workspaceId) && !CentralCspClient.isValidId(workspaceId)) {
                throw new CentralCspGraphQLException(CentralCspConstants.GQL_ERROR_INVALID_ID, "workspaceId");
            }
            if (StringUtils.isNotBlank(applicationId) && !CentralCspClient.isValidId(applicationId)) {
                throw new CentralCspGraphQLException(CentralCspConstants.GQL_ERROR_INVALID_ID, "applicationId");
            }

            // 5. Persist the rest
            patch.workspaceId = workspaceId;
            patch.workspaceName = workspaceName;
            patch.applicationId = applicationId;
            patch.applicationName = applicationName;
            patch.digestEnabled = digestEnabled;
            patch.webhookEnabled = webhookEnabled;
            patch.webhookSecret = webhookSecret;
            patch.slackEnabled = slackEnabled;
            patch.slackWebhookUrl = slackWebhookUrl;
            if (newValidationStatus != null) {
                patch.apiKeyValidationStatus = newValidationStatus;
            }

            SiteSettings saved = service().save(siteKey, patch);

            // 6. (Re)schedule if needed.
            CentralCspDigestScheduler sched = scheduler();
            if (sched != null) {
                sched.rescheduleSite(siteKey);
            }

            return new GqlCentralCspSettings(saved, computeEffective(saved));
        } catch (CentralCspGraphQLException e) {
            throw e;
        } catch (javax.jcr.AccessDeniedException e) {
            throw new CentralCspGraphQLException(CentralCspConstants.GQL_ERROR_ACCESS_DENIED, e.getMessage());
        } catch (Exception e) {
            // SEC-010: log details server-side; return a constant detail to the caller
            // so implementation classes (NPE, ItemNotFound, etc.) cannot fingerprint the backend.
            LOGGER.error("updateCentralCspSettings failed for site {} ({})", siteKey, e.getClass().getSimpleName(), e);
            throw new CentralCspGraphQLException("INTERNAL_ERROR", "internal_error");
        }
    }

    @GraphQLField
    @GraphQLName("clearCentralCspApiKey")
    public static Boolean clearCentralCspApiKey(@GraphQLName("siteKey") @GraphQLNonNull String siteKey) {
        return doClear(siteKey, "apiKey");
    }

    @GraphQLField
    @GraphQLName("clearCentralCspWebhookSecret")
    public static Boolean clearCentralCspWebhookSecret(@GraphQLName("siteKey") @GraphQLNonNull String siteKey) {
        return doClear(siteKey, "webhookSecret");
    }

    @GraphQLField
    @GraphQLName("clearCentralCspSlackWebhookUrl")
    public static Boolean clearCentralCspSlackWebhookUrl(@GraphQLName("siteKey") @GraphQLNonNull String siteKey) {
        return doClear(siteKey, "slackWebhookUrl");
    }

    private static Boolean doClear(String siteKey, String target) {
        try {
            CentralCspPermissions.requireSiteAdmin(siteKey);
            CentralCspSettingsService svc = service();
            switch (target) {
                case "apiKey": svc.clearApiKey(siteKey); break;
                case "webhookSecret": svc.clearWebhookSecret(siteKey); break;
                case "slackWebhookUrl": svc.clearSlackWebhookUrl(siteKey); break;
                default: return false;
            }
            return true;
        } catch (javax.jcr.AccessDeniedException e) {
            throw new CentralCspGraphQLException(CentralCspConstants.GQL_ERROR_ACCESS_DENIED, e.getMessage());
        } catch (Exception e) {
            LOGGER.error("clear {} failed for {}", target, siteKey, e);
            return false;
        }
    }

    @GraphQLField
    @GraphQLName("sendCentralCspTestDigest")
    public static GqlCentralCspTestDigestResult sendCentralCspTestDigest(
            @GraphQLName("siteKey") @GraphQLNonNull String siteKey,
            @GraphQLName("channels") List<String> channels) {
        try {
            CentralCspPermissions.requireSiteAdmin(siteKey);
            List<String> targets = channels == null ? Collections.emptyList() : channels;
            NotificationDispatcher.DigestRunOutcome outcome = CentralCspDigestJob.runOnce(siteKey, true,
                    targets,
                    service(),
                    BundleUtils.getOsgiService(CentralCspClient.class, null),
                    BundleUtils.getOsgiService(NotificationDispatcher.class, null));
            SiteSettings s = service().read(siteKey);
            List<GqlCentralCspChannelStatus> perChannel = buildLiveChannelStatuses(s, outcome);
            return new GqlCentralCspTestDigestResult(true, perChannel);
        } catch (javax.jcr.AccessDeniedException e) {
            throw new CentralCspGraphQLException(CentralCspConstants.GQL_ERROR_ACCESS_DENIED, e.getMessage());
        } catch (Exception e) {
            LOGGER.error("sendCentralCspTestDigest failed for {}", siteKey, e);
            return new GqlCentralCspTestDigestResult(false, Collections.emptyList());
        }
    }

    /**
     * Build the per-channel status list for a test digest response. Uses the live
     * dispatcher outcome (since test runs do NOT persist channelStatuses on the
     * site node) and falls back to the persisted view for channels that were not
     * dispatched in this run, so the UI always sees an entry per configured channel.
     */
    private static List<GqlCentralCspChannelStatus> buildLiveChannelStatuses(SiteSettings s,
                                                                             NotificationDispatcher.DigestRunOutcome outcome) {
        List<GqlCentralCspChannelStatus> persisted = new GqlCentralCspSettings(s, computeEffective(s))
                .getChannelStatuses();
        if (outcome == null || outcome.getPerChannel() == null || outcome.getPerChannel().isEmpty()) {
            return persisted;
        }
        java.util.Map<String, org.jahia.community.centralcsp.notification.DeliveryResult> byName =
                new java.util.HashMap<>();
        for (org.jahia.community.centralcsp.notification.DeliveryResult r : outcome.getPerChannel()) {
            byName.put(r.getChannelName(), r);
        }
        List<GqlCentralCspChannelStatus> out = new ArrayList<>(persisted.size());
        for (GqlCentralCspChannelStatus c : persisted) {
            org.jahia.community.centralcsp.notification.DeliveryResult live = byName.get(c.getName());
            if (live == null) {
                out.add(c);
            } else {
                String at = live.getAttemptedAt() == null ? null
                        : java.time.format.DateTimeFormatter.ISO_INSTANT.format(live.getAttemptedAt());
                out.add(new GqlCentralCspChannelStatus(
                        c.getName(),
                        c.getEnabled(),
                        at,
                        live.isSuccess() ? CentralCspConstants.DIGEST_STATUS_SUCCESS : CentralCspConstants.DIGEST_STATUS_FAILURE,
                        live.getRedactedError()));
            }
        }
        return out;
    }

    @GraphQLField
    @GraphQLName("resetCentralCspCursor")
    public static Boolean resetCentralCspCursor(
            @GraphQLName("siteKey") @GraphQLNonNull String siteKey,
            @GraphQLName("cursor") String cursor) {
        try {
            CentralCspPermissions.requireSiteAdmin(siteKey);
            if (StringUtils.isBlank(cursor)) {
                // unset = "since now" - store now as cursor so next tick fetches forward-only.
                service().advanceCursor(siteKey, Instant.now());
            } else {
                Instant c;
                try {
                    c = Instant.parse(cursor);
                } catch (Exception e) {
                    return false;
                }
                service().advanceCursor(siteKey, c);
            }
            return true;
        } catch (javax.jcr.AccessDeniedException e) {
            throw new CentralCspGraphQLException(CentralCspConstants.GQL_ERROR_ACCESS_DENIED, e.getMessage());
        } catch (Exception e) {
            LOGGER.error("resetCentralCspCursor failed for {}", siteKey, e);
            return false;
        }
    }

    private static List<String> computeEffective(SiteSettings s) {
        if (s.getDigestRecipients() != null && !s.getDigestRecipients().isEmpty()) {
            return s.getDigestRecipients();
        }
        String fb = service().resolveDefaultRecipient(s.getSiteKey());
        return StringUtils.isBlank(fb) ? Collections.emptyList() : Collections.singletonList(fb);
    }

    private static CentralCspSettingsService service() {
        return BundleUtils.getOsgiService(CentralCspSettingsService.class, null);
    }

    private static CentralCspClient client() {
        return BundleUtils.getOsgiService(CentralCspClient.class, null);
    }

    private static CentralCspDigestScheduler scheduler() {
        return BundleUtils.getOsgiService(CentralCspDigestScheduler.class, null);
    }
}
