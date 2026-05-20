package org.jahia.community.centralcsp.graphql;

import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;
import org.jahia.community.centralcsp.CentralCspConstants;
import org.jahia.community.centralcsp.service.model.SiteSettings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * GraphQL projection of {@link SiteSettings}. Secrets are never exposed:
 * only {@code hasApiKey}/{@code apiKeyMasked}, {@code hasWebhookSecret},
 * {@code webhookUrlMask}/{@code slackWebhookUrlMask}.
 */
@GraphQLName("GqlCentralCspSettings")
public class GqlCentralCspSettings {

    private final SiteSettings s;
    private final List<String> effectiveRecipients;

    public GqlCentralCspSettings(SiteSettings s, List<String> effectiveRecipients) {
        this.s = s;
        this.effectiveRecipients = effectiveRecipients == null ? Collections.emptyList() : effectiveRecipients;
    }

    @GraphQLField
    @GraphQLNonNull
    public String getSiteKey() { return s.getSiteKey(); }

    @GraphQLField
    @GraphQLNonNull
    public Boolean getHasApiKey() { return s.hasApiKey(); }

    @GraphQLField
    public String getApiKeyMasked() {
        String k = s.getApiKey();
        if (k == null || k.isEmpty()) return null;
        int n = k.length();
        return "****" + k.substring(Math.max(0, n - 4));
    }

    @GraphQLField
    @GraphQLNonNull
    public String getApiKeyValidationStatus() {
        return s.getApiKeyValidationStatus() == null ? CentralCspConstants.STATUS_UNVALIDATED : s.getApiKeyValidationStatus();
    }

    @GraphQLField public String getWorkspaceId() { return s.getWorkspaceId(); }
    @GraphQLField public String getWorkspaceName() { return s.getWorkspaceName(); }
    @GraphQLField public String getApplicationId() { return s.getApplicationId(); }
    @GraphQLField public String getApplicationName() { return s.getApplicationName(); }

    @GraphQLField
    @GraphQLNonNull
    public Boolean getDigestEnabled() { return s.isDigestEnabled(); }

    @GraphQLField
    @GraphQLNonNull
    public String getDigestCronExpression() {
        return s.getDigestCronExpression() == null
                ? CentralCspConstants.DEFAULT_DIGEST_CRON : s.getDigestCronExpression();
    }

    @GraphQLField
    @GraphQLNonNull
    public List<String> getDigestRecipients() {
        return s.getDigestRecipients() == null ? Collections.emptyList() : s.getDigestRecipients();
    }

    @GraphQLField
    @GraphQLNonNull
    public List<String> getEffectiveRecipients() { return effectiveRecipients; }

    @GraphQLField
    @GraphQLNonNull
    public Boolean getWebhookEnabled() { return s.isWebhookEnabled(); }

    @GraphQLField
    public String getWebhookUrlMask() { return maskUrl(s.getWebhookUrl()); }

    @GraphQLField
    @GraphQLNonNull
    public Boolean getHasWebhookSecret() { return s.hasWebhookSecret(); }

    @GraphQLField
    @GraphQLNonNull
    public Boolean getSlackEnabled() { return s.isSlackEnabled(); }

    @GraphQLField
    public String getSlackWebhookUrlMask() { return maskUrl(s.getSlackWebhookUrl()); }

    @GraphQLField
    @GraphQLNonNull
    public List<GqlCentralCspChannelStatus> getChannelStatuses() {
        Map<String, String> byName = new HashMap<>();
        if (s.getChannelStatuses() != null) {
            for (String raw : s.getChannelStatuses()) {
                String[] p = raw.split("\\|", 2);
                if (p.length > 0) {
                    byName.put(p[0], raw);
                }
            }
        }
        List<GqlCentralCspChannelStatus> out = new ArrayList<>(3);
        out.add(GqlCentralCspChannelStatus.parse(byName.get(CentralCspConstants.CHANNEL_EMAIL),
                !(s.getDigestRecipients() == null || s.getDigestRecipients().isEmpty()) || !effectiveRecipients.isEmpty()));
        // For email "enabled" we treat any recipients as enabled (config-driven).
        out.set(0, withName(out.get(0), CentralCspConstants.CHANNEL_EMAIL));
        out.add(withName(GqlCentralCspChannelStatus.parse(byName.get(CentralCspConstants.CHANNEL_WEBHOOK), s.isWebhookEnabled()),
                CentralCspConstants.CHANNEL_WEBHOOK));
        out.add(withName(GqlCentralCspChannelStatus.parse(byName.get(CentralCspConstants.CHANNEL_SLACK), s.isSlackEnabled()),
                CentralCspConstants.CHANNEL_SLACK));
        return out;
    }

    private static GqlCentralCspChannelStatus withName(GqlCentralCspChannelStatus c, String name) {
        return new GqlCentralCspChannelStatus(name, c.getEnabled(), c.getLastDeliveryAt(),
                c.getLastStatus(), c.getLastError());
    }

    @GraphQLField
    public String getLastCursor() {
        return s.getLastCursor() == null ? null : s.getLastCursor().toString();
    }

    private static String maskUrl(String url) {
        if (url == null || url.isEmpty()) return null;
        try {
            int schemeEnd = url.indexOf("://");
            int hostEnd = schemeEnd < 0 ? -1 : url.indexOf('/', schemeEnd + 3);
            String prefix = hostEnd < 0 ? url : url.substring(0, hostEnd);
            String suffix = url.length() >= 4 ? url.substring(url.length() - 4) : url;
            return prefix + "/..." + suffix;
        } catch (RuntimeException e) {
            return "***";
        }
    }
}
