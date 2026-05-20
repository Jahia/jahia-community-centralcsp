import {gql} from '@apollo/client';

// SETTINGS_FIELDS — full GqlCentralCspSettings projection used by every
// query/mutation that returns settings. Keep in sync with §6.6 of SPEC.md.
export const SETTINGS_FIELDS = gql`
    fragment CentralCspSettingsFields on GqlCentralCspSettings {
        siteKey
        hasApiKey
        apiKeyMask
        apiKeyValidationStatus
        workspaceId
        applicationId
        applicationName
        digestEnabled
        digestCronExpression
        digestRecipients
        effectiveRecipients
        webhookEnabled
        webhookUrl
        webhookUrlMask
        hasWebhookSecret
        slackEnabled
        slackWebhookUrlMask
        channelStatuses {
            name
            enabled
            lastDeliveryAt
            lastStatus
            lastError
        }
    }
`;
