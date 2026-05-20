package org.jahia.community.centralcsp.service;

import java.util.List;

/**
 * Partial-update value object passed to {@link CentralCspSettingsService#save}.
 * Any {@code null} field is left untouched. Use {@code clearX} service methods to remove a value.
 */
public final class SiteSettingsPatch {

    public String apiKey;
    public String workspaceId;
    public String workspaceName;
    public String applicationId;
    public String applicationName;
    public Boolean digestEnabled;
    public String digestCronExpression;
    public List<String> digestRecipients;
    public Boolean webhookEnabled;
    public String webhookUrl;
    public String webhookSecret;
    public Boolean slackEnabled;
    public String slackWebhookUrl;
    public String apiKeyValidationStatus;
}
