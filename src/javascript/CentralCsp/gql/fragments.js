import {gql} from '@apollo/client';

// SETTINGS_FIELDS — full GqlCentralCspSettings projection used by every
// query/mutation that returns settings. Keep in sync with §6.6 of SPEC.md.
export const SETTINGS_FIELDS = gql`
    fragment CentralCspSettingsFields on GqlCentralCspSettings {
        siteKey
        hasApiKey
        # SEC-013: field is named apiKeyMasked on the backend (not apiKeyMask).
        apiKeyMasked
        apiKeyValidationStatus
        workspaceId
        workspaceName
        applicationId
        applicationName
        digestEnabled
        digestCronExpression
        digestRecipients
        effectiveRecipients
        webhookEnabled
        # SEC-006: backend exposes only the masked URL; the raw webhookUrl is
        # never returned to the browser. Use webhookUrlMask everywhere.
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
