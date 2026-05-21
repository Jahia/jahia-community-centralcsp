import React from 'react';
import PropTypes from 'prop-types';
import {useTranslation} from 'react-i18next';
import {Chip} from '@jahia/moonstone';
import {Check, Cancel, Minimize} from '@jahia/moonstone/dist/icons';

/*
 * ACCESSIBILITY.md §4.9 + §6.3 — three labelled states (OK / Failed / Never run);
 * icon is decorative (aria-hidden). Colour is never the sole carrier of meaning.
 *
 * Rendered via Moonstone <Chip>, same visual family as ValidationStatusPill.
 * No role="status" here — this badge describes past delivery state and is not
 * a live region; adding role=status would cause AT to re-announce on every
 * re-render.
 */
const STATE_TO_KEY = {
    OK: 'channelStatus.ok',
    FAILED: 'channelStatus.failed',
    NEVER_RUN: 'channelStatus.neverRun'
};

const STATE_TO_ICON = {
    OK: <Check aria-hidden="true"/>,
    FAILED: <Cancel aria-hidden="true"/>,
    NEVER_RUN: <Minimize aria-hidden="true"/>
};

const STATE_TO_COLOR = {
    OK: 'success',
    FAILED: 'danger',
    NEVER_RUN: 'default'
};

export function ChannelStatusBadge({status, lastDeliveryAt}) {
    const {t} = useTranslation('jahia-community-centralcsp');
    const safe = STATE_TO_KEY[status] ? status : 'NEVER_RUN';
    const label = t(STATE_TO_KEY[safe]) + (lastDeliveryAt ? ` — ${lastDeliveryAt}` : '');

    return (
        <Chip
            color={STATE_TO_COLOR[safe]}
            icon={STATE_TO_ICON[safe]}
            label={label}
        />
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
