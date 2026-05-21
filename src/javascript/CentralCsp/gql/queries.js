import {gql} from '@apollo/client';
import {SETTINGS_FIELDS} from './fragments';

export const GET_CENTRALCSP_SETTINGS = gql`
    ${SETTINGS_FIELDS}
    query CentralCspSettings($siteKey: String!) {
        centralCspSettings(siteKey: $siteKey) {
            ...CentralCspSettingsFields
        }
    }
`;

export const GET_CENTRALCSP_WORKSPACES = gql`
    query CentralCspWorkspaces($siteKey: String!) {
        centralCspWorkspaces(siteKey: $siteKey) {
            id
            name
        }
    }
`;

export const GET_CENTRALCSP_APPLICATIONS = gql`
    query CentralCspApplications($siteKey: String!, $workspaceId: String!) {
        centralCspApplications(siteKey: $siteKey, workspaceId: $workspaceId) {
            id
            name
        }
    }
`;

export const GET_CENTRALCSP_VIOLATIONS = gql`
    query CentralCspViolations($siteKey: String!, $after: String, $limit: Int) {
        centralCspViolations(siteKey: $siteKey, after: $after, limit: $limit) {
            data {
                id
                createdAt
                directive
                blockedURI
                documentURI
                blockedOrigin
                documentOrigin
                browserName
                browserVersion
                browserPlatform
                policy
                disposition
                statusCode
            }
            nextCursor
            limit
        }
    }
`;

export const GET_CENTRALCSP_DIGEST_STATUS = gql`
    query CentralCspDigestStatus($siteKey: String!) {
        centralCspDigestStatus(siteKey: $siteKey) {
            lastDigestRunAt
            lastDigestStatus
            lastDigestError
            lastCursor
            nextFireTime
        }
    }
`;

export const UPDATE_CENTRALCSP_SETTINGS = gql`
    ${SETTINGS_FIELDS}
    mutation UpdateCentralCspSettings(
        $siteKey: String!
        $apiKey: String
        $workspaceId: String
        $applicationId: String
        $applicationName: String
        $digestEnabled: Boolean
        $digestCronExpression: String
        $digestRecipients: [String!]
        $webhookEnabled: Boolean
        $webhookUrl: String
        $webhookSecret: String
        $slackEnabled: Boolean
        $slackWebhookUrl: String
    ) {
        updateCentralCspSettings(
            siteKey: $siteKey
            apiKey: $apiKey
            workspaceId: $workspaceId
            applicationId: $applicationId
            applicationName: $applicationName
            digestEnabled: $digestEnabled
            digestCronExpression: $digestCronExpression
            digestRecipients: $digestRecipients
            webhookEnabled: $webhookEnabled
            webhookUrl: $webhookUrl
            webhookSecret: $webhookSecret
            slackEnabled: $slackEnabled
            slackWebhookUrl: $slackWebhookUrl
        ) {
            ...CentralCspSettingsFields
        }
    }
`;

export const SEND_CENTRALCSP_TEST_DIGEST = gql`
    mutation SendCentralCspTestDigest($siteKey: String!, $channels: [String!]) {
        sendCentralCspTestDigest(siteKey: $siteKey, channels: $channels) {
            success
            channelStatuses {
                name
                enabled
                lastDeliveryAt
                lastStatus
                lastError
            }
        }
    }
`;

export const RESET_CENTRALCSP_CURSOR = gql`
    ${SETTINGS_FIELDS}
    mutation ResetCentralCspCursor($siteKey: String!) {
        resetCentralCspCursor(siteKey: $siteKey) {
            ...CentralCspSettingsFields
        }
    }
`;
