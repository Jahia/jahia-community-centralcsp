package org.jahia.community.centralcsp.service.model;

import java.time.Instant;
import java.util.Collections;
import java.util.List;

/**
 * Immutable per-site CentralCSP settings.
 *
 * <p>Built via {@link Builder}. {@code apiKey}, {@code webhookSecret} and {@code slackWebhookUrl}
 * are secrets; they are read only by code that needs to use them and never returned to GraphQL clients.</p>
 *
 * <p>Fields wrapped in {@link FieldUpdate} on the builder denote tri-state updates (not set / clear / set).</p>
 */
public final class SiteSettings {

    private final String siteKey;
    private final String apiKey;
    private final String workspaceId;
    private final String workspaceName;
    private final String applicationId;
    private final String applicationName;
    private final boolean digestEnabled;
    private final String digestCronExpression;
    private final List<String> digestRecipients;
    private final boolean webhookEnabled;
    private final String webhookUrl;
    private final String webhookSecret;
    private final boolean slackEnabled;
    private final String slackWebhookUrl;
    private final String apiKeyValidationStatus;
    private final Instant lastCursor;
    private final Instant lastDigestRunAt;
    private final String lastDigestStatus;
    private final String lastDigestError;
    private final List<String> channelStatuses;

    private SiteSettings(Builder b) {
        this.siteKey = b.siteKey;
        this.apiKey = b.apiKey;
        this.workspaceId = b.workspaceId;
        this.workspaceName = b.workspaceName;
        this.applicationId = b.applicationId;
        this.applicationName = b.applicationName;
        this.digestEnabled = b.digestEnabled;
        this.digestCronExpression = b.digestCronExpression;
        this.digestRecipients = b.digestRecipients == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(b.digestRecipients);
        this.webhookEnabled = b.webhookEnabled;
        this.webhookUrl = b.webhookUrl;
        this.webhookSecret = b.webhookSecret;
        this.slackEnabled = b.slackEnabled;
        this.slackWebhookUrl = b.slackWebhookUrl;
        this.apiKeyValidationStatus = b.apiKeyValidationStatus;
        this.lastCursor = b.lastCursor;
        this.lastDigestRunAt = b.lastDigestRunAt;
        this.lastDigestStatus = b.lastDigestStatus;
        this.lastDigestError = b.lastDigestError;
        this.channelStatuses = b.channelStatuses == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(b.channelStatuses);
    }

    public String getSiteKey() { return siteKey; }
    public String getApiKey() { return apiKey; }
    public boolean hasApiKey() { return apiKey != null && !apiKey.isEmpty(); }
    public String getWorkspaceId() { return workspaceId; }
    public String getWorkspaceName() { return workspaceName; }
    public String getApplicationId() { return applicationId; }
    public String getApplicationName() { return applicationName; }
    public boolean isDigestEnabled() { return digestEnabled; }
    public String getDigestCronExpression() { return digestCronExpression; }
    public List<String> getDigestRecipients() { return digestRecipients; }
    public boolean isWebhookEnabled() { return webhookEnabled; }
    public String getWebhookUrl() { return webhookUrl; }
    public String getWebhookSecret() { return webhookSecret; }
    public boolean hasWebhookSecret() { return webhookSecret != null && !webhookSecret.isEmpty(); }
    public boolean isSlackEnabled() { return slackEnabled; }
    public String getSlackWebhookUrl() { return slackWebhookUrl; }
    public String getApiKeyValidationStatus() { return apiKeyValidationStatus; }
    public Instant getLastCursor() { return lastCursor; }
    public Instant getLastDigestRunAt() { return lastDigestRunAt; }
    public String getLastDigestStatus() { return lastDigestStatus; }
    public String getLastDigestError() { return lastDigestError; }
    public List<String> getChannelStatuses() { return channelStatuses; }

    public static Builder builder(String siteKey) {
        return new Builder().siteKey(siteKey);
    }

    public static final class Builder {
        private String siteKey;
        private String apiKey;
        private String workspaceId;
        private String workspaceName;
        private String applicationId;
        private String applicationName;
        private boolean digestEnabled;
        private String digestCronExpression;
        private List<String> digestRecipients;
        private boolean webhookEnabled;
        private String webhookUrl;
        private String webhookSecret;
        private boolean slackEnabled;
        private String slackWebhookUrl;
        private String apiKeyValidationStatus;
        private Instant lastCursor;
        private Instant lastDigestRunAt;
        private String lastDigestStatus;
        private String lastDigestError;
        private List<String> channelStatuses;

        public Builder siteKey(String v) { this.siteKey = v; return this; }
        public Builder apiKey(String v) { this.apiKey = v; return this; }
        public Builder workspaceId(String v) { this.workspaceId = v; return this; }
        public Builder workspaceName(String v) { this.workspaceName = v; return this; }
        public Builder applicationId(String v) { this.applicationId = v; return this; }
        public Builder applicationName(String v) { this.applicationName = v; return this; }
        public Builder digestEnabled(boolean v) { this.digestEnabled = v; return this; }
        public Builder digestCronExpression(String v) { this.digestCronExpression = v; return this; }
        public Builder digestRecipients(List<String> v) { this.digestRecipients = v; return this; }
        public Builder webhookEnabled(boolean v) { this.webhookEnabled = v; return this; }
        public Builder webhookUrl(String v) { this.webhookUrl = v; return this; }
        public Builder webhookSecret(String v) { this.webhookSecret = v; return this; }
        public Builder slackEnabled(boolean v) { this.slackEnabled = v; return this; }
        public Builder slackWebhookUrl(String v) { this.slackWebhookUrl = v; return this; }
        public Builder apiKeyValidationStatus(String v) { this.apiKeyValidationStatus = v; return this; }
        public Builder lastCursor(Instant v) { this.lastCursor = v; return this; }
        public Builder lastDigestRunAt(Instant v) { this.lastDigestRunAt = v; return this; }
        public Builder lastDigestStatus(String v) { this.lastDigestStatus = v; return this; }
        public Builder lastDigestError(String v) { this.lastDigestError = v; return this; }
        public Builder channelStatuses(List<String> v) { this.channelStatuses = v; return this; }

        public SiteSettings build() {
            return new SiteSettings(this);
        }
    }
}
