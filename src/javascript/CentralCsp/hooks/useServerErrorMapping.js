/*
 * Single source of truth for ACCESSIBILITY.md §5 - server error → field mapping.
 *
 * Given an ApolloError (or any error with a .graphQLErrors array carrying
 * extensions.code), return:
 *   { messageKey, focusTargetId, region, channel?, value? }
 *
 * Callers are responsible for:
 *   - rendering t(messageKey) in the matching error span
 *   - setting aria-invalid + aria-describedby on the focusTargetId
 *   - emitting the message to the matching live region (polite/assertive)
 */

const TABLE = {
    INVALID_API_KEY: {
        messageKey: 'errors.apiKey.invalid',
        focusTargetId: 'ccsp-apiKey',
        region: 'assertive'
    },
    INVALID_CRON: {
        messageKey: 'errors.cron.invalid',
        focusTargetId: 'ccsp-cron',
        region: 'assertive'
    },
    INVALID_RECIPIENT: {
        messageKey: 'errors.recipients.invalid',
        focusTargetId: 'ccsp-recipients-input',
        region: 'assertive'
    },
    ACCESS_DENIED: {
        messageKey: 'errors.permission.denied',
        focusTargetId: null,
        region: 'assertive'
    },
    INTERNAL_ERROR: {
        messageKey: 'errors.update.failed',
        focusTargetId: null,
        region: 'assertive'
    }
};

export function mapGraphQLError(error) {
    if (!error || !error.graphQLErrors || error.graphQLErrors.length === 0) {
        return {
            messageKey: 'errors.update.failed',
            focusTargetId: null,
            region: 'assertive'
        };
    }

    const first = error.graphQLErrors[0];
    const ext = first.extensions || {};
    const code = ext.code;

    if (code === 'WEBHOOK_URL_NOT_ALLOWED') {
        const channel = ext.channel || 'webhook';
        if (channel === 'slack') {
            return {
                messageKey: 'errors.slackWebhookUrl.notAllowed',
                focusTargetId: 'ccsp-slackWebhookUrl',
                region: 'assertive',
                channel
            };
        }
        return {
            messageKey: 'errors.webhookUrl.notAllowed',
            focusTargetId: 'ccsp-webhookUrl',
            region: 'assertive',
            channel
        };
    }

    if (code && TABLE[code]) {
        return {...TABLE[code], value: ext.value || null};
    }

    return {
        messageKey: 'errors.update.failed',
        focusTargetId: null,
        region: 'assertive'
    };
}

export default function useServerErrorMapping() {
    return mapGraphQLError;
}
