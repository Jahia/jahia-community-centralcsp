import React from 'react';
import PropTypes from 'prop-types';
import {useTranslation} from 'react-i18next';
import styles from '../styles/CentralCsp.module.scss';

/*
 * ACCESSIBILITY.md §4.9 + §6.3 — three labelled states (OK / Failed / Never run);
 * icon is decorative (aria-hidden). Colour is never the sole carrier of meaning.
 */
const STATE_TO_KEY = {
    OK: 'channelStatus.ok',
    FAILED: 'channelStatus.failed',
    NEVER_RUN: 'channelStatus.neverRun'
};

const STATE_TO_ICON = {
    OK: '✓',
    FAILED: '✗',
    NEVER_RUN: '—'
};

const STATE_TO_CLASS = {
    OK: 'ccsp_badge__ok',
    FAILED: 'ccsp_badge__failed',
    NEVER_RUN: 'ccsp_badge__never'
};

export function ChannelStatusBadge({status, lastDeliveryAt}) {
    const {t} = useTranslation('jahia-community-centralcsp');
    const safe = STATE_TO_KEY[status] ? status : 'NEVER_RUN';

    return (
        <span className={`${styles.ccsp_badge} ${styles[STATE_TO_CLASS[safe]]}`}>
            <span aria-hidden="true" className={styles.ccsp_badge_icon}>
                {STATE_TO_ICON[safe]}
            </span>
            <span className={styles.ccsp_badge_text}>
                {t(STATE_TO_KEY[safe])}
                {lastDeliveryAt ? ` — ${lastDeliveryAt}` : ''}
            </span>
        </span>
    );
}

ChannelStatusBadge.propTypes = {
    status: PropTypes.oneOf(['OK', 'FAILED', 'NEVER_RUN', null]),
    lastDeliveryAt: PropTypes.string
};

ChannelStatusBadge.defaultProps = {
    status: 'NEVER_RUN',
    lastDeliveryAt: null
};

export default ChannelStatusBadge;
