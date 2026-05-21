import React, {useEffect, useMemo, useRef, useState} from 'react';
import PropTypes from 'prop-types';
import {useMutation, useQuery} from '@apollo/client';
import {useTranslation} from 'react-i18next';
import {Banner, Button, Dropdown, Field, Input, Typography} from '@jahia/moonstone';
import styles from './styles/CentralCsp.module.scss';
import {useCentralCspSettings} from './hooks/useCentralCspSettings';
import {mapGraphQLError} from './hooks/useServerErrorMapping';
import {useLiveRegions} from './components/LiveRegions';
import ValidationStatusPill from './components/ValidationStatusPill';
import ChannelCard from './components/ChannelCard';
import RecipientsChipInput from './components/RecipientsChipInput';
import SecretField from './components/SecretField';
import {
    GET_CENTRALCSP_APPLICATIONS,
    GET_CENTRALCSP_WORKSPACES,
    RESET_CENTRALCSP_CURSOR,
    SEND_CENTRALCSP_TEST_DIGEST
} from './gql/queries';

// Lightweight cron interpretation — covers the common shapes (Quartz 6-field).
// Anything we cannot interpret falls back to the raw expression.
function describeCron(expr, t) {
    if (!expr) {
        return '';
    }

    const parts = expr.trim().split(/\s+/);
    // Quartz: sec min hour day-of-month month day-of-week [year]
    if (parts.length < 6) {
        return t('cron.hint.unparsable');
    }

    const [sec, min, hour, dom, mon, dow] = parts;
    // Common: '0 0 H * * ?' — daily at H:00
    if (sec === '0' && /^\d+$/.test(min) && /^\d+$/.test(hour) && dom === '*' && mon === '*' && dow === '?') {
        return t('cron.hint.dailyAt', {time: `${hour.padStart(2, '0')}:${min.padStart(2, '0')}`});
    }

    if (sec === '0' && /^\d+$/.test(min) && hour === '*' && dom === '*' && mon === '*' && dow === '?') {
        return t('cron.hint.hourlyAt', {minute: min.padStart(2, '0')});
    }

    return t('cron.hint.custom', {expr});
}

export function SettingsTab({siteKey, panelHeadingRef}) {
    const {t} = useTranslation('jahia-community-centralcsp');
    const {announcePolite, announceAssertive} = useLiveRegions();
    const {settings, loading, error, saving, update, refetch} = useCentralCspSettings(siteKey);

    // Local form state — synced from server settings.
    const [apiKey, setApiKey] = useState('');
    const [editingApiKey, setEditingApiKey] = useState(false);
    const [workspaceId, setWorkspaceId] = useState(null);
    const [applicationId, setApplicationId] = useState(null);
    const [applicationName, setApplicationName] = useState(null);
    const [digestEnabled, setDigestEnabled] = useState(false);
    const [digestCronExpression, setDigestCronExpression] = useState('0 0 8 * * ?');
    const [digestRecipients, setDigestRecipients] = useState([]);
    const [webhookEnabled, setWebhookEnabled] = useState(false);
    const [webhookUrl, setWebhookUrl] = useState('');
    // SEC-006: track whether a webhook URL is set server-side without ever
    // receiving the raw URL in the browser. The user must re-enter the URL
    // to change it (mirrors the secret pattern).
    const [editingWebhookUrl, setEditingWebhookUrl] = useState(false);
    const [webhookSecret, setWebhookSecret] = useState('');
    const [slackEnabled, setSlackEnabled] = useState(false);
    const [slackWebhookUrl, setSlackWebhookUrl] = useState('');

    // Per-field error state.
    const [errors, setErrors] = useState({});

    // Debounced cron hint — §4.5 ≥500ms throttle so AT is not spammed.
    const [cronHint, setCronHint] = useState('');
    const cronTimerRef = useRef(null);
    useEffect(() => {
        if (cronTimerRef.current) {
            clearTimeout(cronTimerRef.current);
        }

        cronTimerRef.current = setTimeout(() => {
            setCronHint(describeCron(digestCronExpression, t));
        }, 500);
        return () => {
            if (cronTimerRef.current) {
                clearTimeout(cronTimerRef.current);
            }
        };
    }, [digestCronExpression, t]);

    // Sync local state from server.
    useEffect(() => {
        if (!settings) {
            return;
        }

        setEditingApiKey(!settings.hasApiKey);
        setApiKey('');
        setWorkspaceId(settings.workspaceId || null);
        setApplicationId(settings.applicationId || null);
        setApplicationName(settings.applicationName || null);
        setDigestEnabled(Boolean(settings.digestEnabled));
        setDigestCronExpression(settings.digestCronExpression || '0 0 8 * * ?');
        setDigestRecipients(settings.digestRecipients || []);
        setWebhookEnabled(Boolean(settings.webhookEnabled));
        // SEC-006: never repopulate the raw webhook URL — the server only exposes the mask.
        // The form starts in "set" mode if a URL is configured; user must click Replace to edit.
        setWebhookUrl('');
        setEditingWebhookUrl(!settings.webhookUrlMask);
        setWebhookSecret('');
        setSlackEnabled(Boolean(settings.slackEnabled));
        setSlackWebhookUrl('');
    }, [settings]);

    // Workspaces / Applications — cascading dropdowns (§4.4).
    const hasValidKey = settings && settings.hasApiKey && settings.apiKeyValidationStatus === 'OK';
    const {data: workspacesData, loading: workspacesLoading} = useQuery(GET_CENTRALCSP_WORKSPACES, {
        variables: {siteKey},
        skip: !hasValidKey
    });
    const {data: applicationsData, loading: applicationsLoading} = useQuery(GET_CENTRALCSP_APPLICATIONS, {
        variables: {siteKey, workspaceId: workspaceId || ''},
        skip: !hasValidKey || !workspaceId
    });

    const prevAppCountRef = useRef(null);
    useEffect(() => {
        const apps = applicationsData && applicationsData.centralCspApplications;
        if (apps && apps.length !== prevAppCountRef.current) {
            prevAppCountRef.current = apps.length;
            announcePolite(t('applications.loadedAnnounce', {count: apps.length}));
        }
    }, [applicationsData, announcePolite, t]);

    const workspaces = (workspacesData && workspacesData.centralCspWorkspaces) || [];
    const applications = (applicationsData && applicationsData.centralCspApplications) || [];

    const [sendTest, {loading: testInFlight}] = useMutation(SEND_CENTRALCSP_TEST_DIGEST);
    const [resetCursor, {loading: resetting}] = useMutation(RESET_CENTRALCSP_CURSOR);

    const focusFirstError = newErrors => {
        const order = [
            'apiKey', 'cron', 'workspace', 'application',
            'recipients', 'webhookUrl', 'slackWebhookUrl'
        ];
        const idMap = {
            apiKey: 'ccsp-apiKey',
            cron: 'ccsp-cron',
            workspace: 'ccsp-workspace',
            application: 'ccsp-application',
            recipients: 'ccsp-recipients-input',
            webhookUrl: 'ccsp-webhookUrl',
            slackWebhookUrl: 'ccsp-slackWebhookUrl'
        };
        for (const key of order) {
            if (newErrors[key]) {
                const el = document.getElementById(idMap[key]);
                if (el) {
                    el.focus();
                }

                return;
            }
        }
    };

    const handleSave = async () => {
        // Client-side validation (light) — server is authoritative.
        const newErrors = {};
        if (!digestCronExpression.trim()) {
            newErrors.cron = t('errors.cron.required');
        }

        if (Object.keys(newErrors).length > 0) {
            setErrors(newErrors);
            focusFirstError(newErrors);
            return;
        }

        try {
            const variables = {
                apiKey: editingApiKey && apiKey ? apiKey : null,
                workspaceId,
                applicationId,
                applicationName,
                digestEnabled,
                digestCronExpression,
                digestRecipients,
                webhookEnabled,
                // SEC-006: only send URL when the user actually typed one (Replace flow).
                webhookUrl: editingWebhookUrl ? webhookUrl : null,
                webhookSecret: webhookSecret || null,
                slackEnabled,
                slackWebhookUrl: slackWebhookUrl || null
            };
            await update(variables);
            announcePolite(t('success.saved'));
            setErrors({});
            setApiKey('');
            setWebhookSecret('');
            setSlackWebhookUrl('');
        } catch (err) {
            const mapped = mapGraphQLError(err);
            const msg = t(mapped.messageKey, {value: mapped.value || ''});
            if (mapped.region === 'assertive') {
                announceAssertive(msg);
            } else {
                announcePolite(msg);
            }

            // Build per-field errors mapping for aria-invalid + describedby.
            const fieldKey = ({
                'ccsp-apiKey': 'apiKey',
                'ccsp-cron': 'cron',
                'ccsp-recipients-input': 'recipients',
                'ccsp-webhookUrl': 'webhookUrl',
                'ccsp-slackWebhookUrl': 'slackWebhookUrl'
            })[mapped.focusTargetId];
            if (fieldKey) {
                const nextErrors = {...errors, [fieldKey]: msg};
                setErrors(nextErrors);
                focusFirstError(nextErrors);
            }
        }
    };

    const handleCancel = () => {
        if (settings) {
            // Re-trigger the syncing effect by refetching.
            refetch();
        }

        setErrors({});
        announcePolite(t('cancel'));
    };

    const handleSendTest = async (channels = null) => {
        try {
            const result = await sendTest({variables: {siteKey, channels}});
            const success = result.data && result.data.sendCentralCspTestDigest && result.data.sendCentralCspTestDigest.success;
            if (success) {
                announcePolite(t('success.testDigestSent'));
            } else {
                announceAssertive(t('errors.testDigest.notTriggered'));
            }
        } catch (err) {
            // SEC-014: never surface raw err.message; map via the same controlled table.
            const mapped = mapGraphQLError(err);
            announceAssertive(t('errors.testDigest.failed', {msg: t(mapped.messageKey)}));
        }
    };

    const handleResetCursor = async () => {
        try {
            await resetCursor({variables: {siteKey}});
            announcePolite(t('success.cursorReset'));
        } catch (err) {
            // SEC-014: never surface raw err.message.
            const mapped = mapGraphQLError(err);
            announceAssertive(t('errors.cursorReset.failed', {msg: t(mapped.messageKey)}));
        }
    };

    const channelStatusByName = useMemo(() => {
        const map = {};
        if (settings && settings.channelStatuses) {
            settings.channelStatuses.forEach(s => {
                map[s.name] = s;
            });
        }

        return map;
    }, [settings]);

    if (loading && !settings) {
        return <div role="status">{t('loading')}</div>;
    }

    if (error) {
        // SEC-014: never echo raw Apollo error text into the DOM.
        return (
            <Banner
                role="alert"
                variant="danger"
                title={t('errors.load.failed', {msg: t(mapGraphQLError(error).messageKey)})}
            >
                <></>
            </Banner>
        );
    }

    const apiKeyValidationStatus = (settings && settings.apiKeyValidationStatus) || 'UNVALIDATED';

    return (
        <div className={styles.ccsp_container}>
            <h2
                ref={panelHeadingRef}
                tabIndex={-1}
                className={styles.ccsp_page_header}
            >
                {t('panel.settingsHeading', {siteKey})}
            </h2>

            <Typography component="p" variant="body" className={styles.ccsp_intro}>
                {t('panel.settingsIntro')}
            </Typography>

            {/* API access section */}
            <section className={styles.ccsp_section} aria-labelledby="ccsp-section-apiaccess">
                <h3 id="ccsp-section-apiaccess">{t('section.apiAccess')}</h3>

                <div className={styles.ccsp_api_key_row}>
                    {editingApiKey ? (
                    <Field label={t('label.apiKey')} id="ccsp-apiKey">
                        <Input
                            id="ccsp-apiKey"
                            type="password"
                            value={apiKey}
                            placeholder={t('placeholder.apiKey')}
                            autoComplete="off"
                            aria-required={!settings || !settings.hasApiKey ? 'true' : undefined}
                            aria-invalid={errors.apiKey ? 'true' : undefined}
                            aria-describedby={[
                                'ccsp-apiKey-validation',
                                errors.apiKey ? 'ccsp-apiKey-error' : null
                            ].filter(Boolean).join(' ')}
                            onChange={e => {
                                setApiKey(e.target.value);
                                if (errors.apiKey) {
                                    setErrors(prev => ({...prev, apiKey: null}));
                                }
                            }}
                        />
                        {errors.apiKey && (
                            <Typography
                                component="span"
                                variant="caption"
                                id="ccsp-apiKey-error"
                                className={styles.ccsp_error_msg}
                            >
                                {errors.apiKey}
                            </Typography>
                        )}
                    </Field>
                ) : (
                    <Field label={t('label.apiKey')} id="ccsp-apiKey-display">
                        <div className={styles.ccsp_secret_set}>
                            <Typography
                                component="span"
                                variant="caption"
                                id="ccsp-apiKey-display"
                                className={styles.ccsp_secret_mask}
                            >
                                {settings && settings.apiKeyMasked
                                    ? settings.apiKeyMasked
                                    : t('label.secretSet')}
                            </Typography>
                            <Button
                                type="button"
                                label={t('label.replaceApiKey')}
                                variant="secondary"
                                size="small"
                                onClick={() => {
                                    setEditingApiKey(true);
                                    setTimeout(() => {
                                        const el = document.getElementById('ccsp-apiKey');
                                        if (el) {
                                            el.focus();
                                        }
                                    }, 0);
                                    announcePolite(t('apiKey.replaceAnnounce'));
                                }}
                            />
                        </div>
                    </Field>
                )}

                    <ValidationStatusPill
                        status={apiKeyValidationStatus}
                        id="ccsp-apiKey-validation"
                    />
                </div>

                {/* Workspace / Application cascade */}
                <div className={styles.ccsp_field_row}>
                    <Field label={t('label.workspaceId')} id="ccsp-workspace">
                        <Dropdown
                            id="ccsp-workspace"
                            isDisabled={!hasValidKey}
                            aria-disabled={!hasValidKey ? 'true' : undefined}
                            aria-busy={workspacesLoading ? 'true' : undefined}
                            aria-describedby={!hasValidKey ? 'ccsp-workspace-hint' : undefined}
                            value={workspaceId || ''}
                            label={
                                workspacesLoading
                                    ? t('label.loadingWorkspaces')
                                    : (workspaces.find(w => w.id === workspaceId) || {}).name || t('placeholder.selectWorkspace')
                            }
                            data={workspaces.map(w => ({label: w.name, value: w.id}))}
                            onChange={(_, item) => {
                                setWorkspaceId(item.value);
                                setApplicationId(null);
                                setApplicationName(null);
                            }}
                        />
                        {!hasValidKey && (
                            <Typography
                                component="span"
                                variant="caption"
                                id="ccsp-workspace-hint"
                                className={styles.ccsp_hint}
                            >
                                {t('hint.saveValidApiKeyFirst')}
                            </Typography>
                        )}
                    </Field>

                    <Field label={t('label.applicationId')} id="ccsp-application">
                        <Dropdown
                            id="ccsp-application"
                            isDisabled={!hasValidKey || !workspaceId}
                            aria-required="true"
                            aria-busy={applicationsLoading ? 'true' : undefined}
                            value={applicationId || ''}
                            label={
                                applicationsLoading
                                    ? t('label.loadingApplications')
                                    : (applications.find(a => a.id === applicationId) || {}).name || t('placeholder.selectApplication')
                            }
                            data={applications.map(a => ({label: a.name, value: a.id}))}
                            onChange={(_, item) => {
                                setApplicationId(item.value);
                                const found = applications.find(a => a.id === item.value);
                                setApplicationName(found ? found.name : null);
                            }}
                        />
                    </Field>
                </div>
            </section>

            {/* Schedule */}
            <section className={styles.ccsp_section} aria-labelledby="ccsp-section-schedule">
                <h3 id="ccsp-section-schedule">{t('section.schedule')}</h3>

                <Field label={t('label.digestEnabled')} id="ccsp-digestEnabled">
                    <label className={styles.ccsp_hint}>
                        <input
                            id="ccsp-digestEnabled"
                            type="checkbox"
                            role="switch"
                            checked={digestEnabled}
                            onChange={e => {
                                setDigestEnabled(e.target.checked);
                                announcePolite(t(e.target.checked ? 'digest.enabledAnnounce' : 'digest.disabledAnnounce'));
                            }}
                        />
                        {' '}{t('label.digestEnabled')}
                    </label>
                </Field>

                <Field label={t('label.digestCronExpression')} id="ccsp-cron">
                    <Input
                        id="ccsp-cron"
                        value={digestCronExpression}
                        aria-required="true"
                        aria-invalid={errors.cron ? 'true' : undefined}
                        aria-describedby={['ccsp-cron-hint', errors.cron ? 'ccsp-cron-error' : null].filter(Boolean).join(' ')}
                        onChange={e => {
                            setDigestCronExpression(e.target.value);
                            if (errors.cron) {
                                setErrors(prev => ({...prev, cron: null}));
                            }
                        }}
                    />
                    {/* §4.5 — hint lives in aria-live=polite, throttled ≥500ms */}
                    <Typography
                        component="span"
                        variant="caption"
                        id="ccsp-cron-hint"
                        aria-live="polite"
                        className={styles.ccsp_hint}
                    >
                        {cronHint}
                    </Typography>
                    {errors.cron && (
                        <Typography
                            component="span"
                            variant="caption"
                            id="ccsp-cron-error"
                            className={styles.ccsp_error_msg}
                        >
                            {errors.cron}
                        </Typography>
                    )}
                </Field>
            </section>

            {/* Channels */}
            <section className={styles.ccsp_section} aria-labelledby="ccsp-section-channels">
                <h3 id="ccsp-section-channels">{t('section.channels')}</h3>

                {/* Email */}
                <ChannelCard
                    id="ccsp-channel-email"
                    name={t('label.channel.email')}
                    badgeStatus={(channelStatusByName.email || {}).lastStatus || 'NEVER_RUN'}
                    badgeLastDeliveryAt={(channelStatusByName.email || {}).lastDeliveryAt}
                    enableToggle={
                        <label className={styles.ccsp_hint}>
                            <input
                                type="checkbox"
                                role="switch"
                                aria-checked={digestEnabled}
                                checked={digestEnabled}
                                id="ccsp-email-enabled"
                                onChange={e => setDigestEnabled(e.target.checked)}
                            />
                            {' '}{t('label.enable')}
                        </label>
                    }
                >
                    <RecipientsChipInput
                        value={digestRecipients}
                        fallbackHint={
                            settings && settings.effectiveRecipients && settings.effectiveRecipients.length > 0
                                ? t('recipients.fallbackHint', {fallback: settings.effectiveRecipients.join(', ')})
                                : null
                        }
                        error={errors.recipients}
                        onChange={setDigestRecipients}
                        onErrorChange={msg => setErrors(prev => ({...prev, recipients: msg}))}
                    />
                    <div className={styles.ccsp_actions}>
                        <Button
                            type="button"
                            label={testInFlight ? t('label.sending') : t('label.sendTest')}
                            variant="secondary"
                            isDisabled={testInFlight}
                            aria-busy={testInFlight ? 'true' : undefined}
                            onClick={() => handleSendTest(['email'])}
                        />
                    </div>
                </ChannelCard>

                {/* Webhook */}
                <ChannelCard
                    id="ccsp-channel-webhook"
                    name={t('label.channel.webhook')}
                    badgeStatus={(channelStatusByName.webhook || {}).lastStatus || 'NEVER_RUN'}
                    badgeLastDeliveryAt={(channelStatusByName.webhook || {}).lastDeliveryAt}
                    enableToggle={
                        <label className={styles.ccsp_hint}>
                            <input
                                type="checkbox"
                                role="switch"
                                aria-checked={webhookEnabled}
                                checked={webhookEnabled}
                                id="ccsp-webhook-enabled"
                                onChange={e => setWebhookEnabled(e.target.checked)}
                            />
                            {' '}{t('label.enable')}
                        </label>
                    }
                >
                    {/* SEC-006: webhook URL never re-populated from server; show masked value
                        + Replace button (mirrors the API key / secret pattern). */}
                    {editingWebhookUrl ? (
                        <Field label={t('label.webhookUrl')} id="ccsp-webhookUrl">
                            <Input
                                id="ccsp-webhookUrl"
                                type="url"
                                inputMode="url"
                                autoComplete="off"
                                value={webhookUrl}
                                placeholder="https://example.com/webhook"
                                aria-invalid={errors.webhookUrl ? 'true' : undefined}
                                aria-describedby={[
                                    'ccsp-webhookUrl-hint',
                                    errors.webhookUrl ? 'ccsp-webhookUrl-error' : null
                                ].filter(Boolean).join(' ')}
                                onChange={e => {
                                    setWebhookUrl(e.target.value);
                                    if (errors.webhookUrl) {
                                        setErrors(prev => ({...prev, webhookUrl: null}));
                                    }
                                }}
                            />
                            <Typography
                                component="span"
                                variant="caption"
                                id="ccsp-webhookUrl-hint"
                                className={styles.ccsp_hint}
                            >
                                {t('hint.webhookUrl')}
                            </Typography>
                            {errors.webhookUrl && (
                                <Typography
                                    component="span"
                                    variant="caption"
                                    id="ccsp-webhookUrl-error"
                                    className={styles.ccsp_error_msg}
                                >
                                    {errors.webhookUrl}
                                </Typography>
                            )}
                        </Field>
                    ) : (
                        <Field label={t('label.webhookUrl')} id="ccsp-webhookUrl-display">
                            <div className={styles.ccsp_secret_set}>
                                <Typography
                                    component="span"
                                    variant="caption"
                                    id="ccsp-webhookUrl-display"
                                    className={styles.ccsp_secret_mask}
                                >
                                    {settings && settings.webhookUrlMask
                                        ? settings.webhookUrlMask
                                        : t('label.secretSet')}
                                </Typography>
                                <Button
                                    type="button"
                                    label={t('label.replaceWebhookUrl')}
                                    variant="secondary"
                                    size="small"
                                    onClick={() => {
                                        setEditingWebhookUrl(true);
                                        setTimeout(() => {
                                            const el = document.getElementById('ccsp-webhookUrl');
                                            if (el) {
                                                el.focus();
                                            }
                                        }, 0);
                                        announcePolite(t('webhookUrl.replaceAnnounce'));
                                    }}
                                />
                            </div>
                        </Field>
                    )}

                    <SecretField
                        id="ccsp-webhookSecret"
                        label={t('label.webhookSecret')}
                        hasValue={Boolean(settings && settings.hasWebhookSecret)}
                        mask={settings && settings.hasWebhookSecret ? t('label.secretSet') : null}
                        value={webhookSecret}
                        placeholder={t('placeholder.webhookSecret')}
                        onChange={setWebhookSecret}
                    />

                    <div className={styles.ccsp_actions}>
                        <Button
                            type="button"
                            label={testInFlight ? t('label.sending') : t('label.sendTest')}
                            variant="secondary"
                            isDisabled={testInFlight}
                            aria-busy={testInFlight ? 'true' : undefined}
                            onClick={() => handleSendTest(['webhook'])}
                        />
                    </div>
                </ChannelCard>

                {/* Slack */}
                <ChannelCard
                    id="ccsp-channel-slack"
                    name={t('label.channel.slack')}
                    badgeStatus={(channelStatusByName.slack || {}).lastStatus || 'NEVER_RUN'}
                    badgeLastDeliveryAt={(channelStatusByName.slack || {}).lastDeliveryAt}
                    enableToggle={
                        <label className={styles.ccsp_hint}>
                            <input
                                type="checkbox"
                                role="switch"
                                aria-checked={slackEnabled}
                                checked={slackEnabled}
                                id="ccsp-slack-enabled"
                                onChange={e => setSlackEnabled(e.target.checked)}
                            />
                            {' '}{t('label.enable')}
                        </label>
                    }
                >
                    <SecretField
                        id="ccsp-slackWebhookUrl"
                        label={t('label.slackWebhookUrl')}
                        hint={t('hint.slackWebhookUrl')}
                        hasValue={Boolean(settings && settings.slackWebhookUrlMask)}
                        mask={settings && settings.slackWebhookUrlMask}
                        value={slackWebhookUrl}
                        placeholder="https://hooks.slack.com/services/..."
                        errorId="ccsp-slackWebhookUrl-error"
                        error={errors.slackWebhookUrl}
                        onChange={setSlackWebhookUrl}
                    />

                    <div className={styles.ccsp_actions}>
                        <Button
                            type="button"
                            label={testInFlight ? t('label.sending') : t('label.sendTest')}
                            variant="secondary"
                            isDisabled={testInFlight}
                            aria-busy={testInFlight ? 'true' : undefined}
                            onClick={() => handleSendTest(['slack'])}
                        />
                    </div>
                </ChannelCard>
            </section>

            {/* Actions */}
            <div className={styles.ccsp_actions}>
                <Button
                    type="button"
                    label={saving ? t('label.saving') : t('label.save')}
                    variant="primary"
                    isDisabled={saving}
                    aria-busy={saving ? 'true' : undefined}
                    onClick={handleSave}
                />
                <Button
                    type="button"
                    label={t('label.cancel')}
                    variant="secondary"
                    isDisabled={saving}
                    onClick={handleCancel}
                />
                <Button
                    type="button"
                    label={t('label.sendTestAll')}
                    variant="ghost"
                    isDisabled={testInFlight}
                    onClick={() => handleSendTest(null)}
                />
                <Button
                    type="button"
                    label={resetting ? t('label.resetting') : t('label.resetCursor')}
                    variant="ghost"
                    isDisabled={resetting}
                    onClick={handleResetCursor}
                />
            </div>
        </div>
    );
}

SettingsTab.propTypes = {
    siteKey: PropTypes.string.isRequired,
    panelHeadingRef: PropTypes.shape({current: PropTypes.any})
};

SettingsTab.defaultProps = {
    panelHeadingRef: null
};

export default SettingsTab;
