import React from 'react';
import PropTypes from 'prop-types';
import {useTranslation} from 'react-i18next';
import {Chip} from '@jahia/moonstone';
import Check from '@jahia/moonstone/dist/icons/components/Check';
import Cancel from '@jahia/moonstone/dist/icons/components/Cancel';
import Warning from '@jahia/moonstone/dist/icons/components/Warning';
import Minimize from '@jahia/moonstone/dist/icons/components/Minimize';

/*
 * ACCESSIBILITY.md §4.3 — role="status" carries the validation state for the
 * API key. Icon shape differs per state (check / cross / warning / dash) so
 * colour is not the sole carrier of meaning. role MUST NOT change after mount.
 *
 * Rendered via Moonstone <Chip>, which spreads arbitrary props onto its
 * outer <div>; role="status" is set explicitly so the announcement contract
 * is preserved. Icons are Moonstone SVG components marked aria-hidden — they
 * reinforce the colour-coded variant; the accessible name comes from the
 * translated label rendered inside the Chip.
 */
const STATE_TO_KEY = {
    OK: 'label.apiKeyValidationStatus.ok',
    UNAUTHORIZED: 'label.apiKeyValidationStatus.unauthorized',
    UNREACHABLE: 'label.apiKeyValidationStatus.unreachable',
    UNVALIDATED: 'label.apiKeyValidationStatus.unvalidated'
};

const STATE_TO_ICON = {
    OK: <Check aria-hidden="true"/>,
    UNAUTHORIZED: <Cancel aria-hidden="true"/>,
    UNREACHABLE: <Warning aria-hidden="true"/>,
    UNVALIDATED: <Minimize aria-hidden="true"/>
};

const STATE_TO_COLOR = {
    OK: 'success',
    UNAUTHORIZED: 'danger',
    UNREACHABLE: 'warning',
    UNVALIDATED: 'default'
};

export function ValidationStatusPill({status, id}) {
    const {t} = useTranslation('jahia-community-centralcsp');
    const safeStatus = STATE_TO_KEY[status] ? status : 'UNVALIDATED';

    return (
        <Chip
            id={id}
            role="status"
            color={STATE_TO_COLOR[safeStatus]}
            icon={STATE_TO_ICON[safeStatus]}
            label={t(STATE_TO_KEY[safeStatus])}
        />
    );
}

ValidationStatusPill.propTypes = {
    status: PropTypes.oneOf(['OK', 'UNAUTHORIZED', 'UNREACHABLE', 'UNVALIDATED']),
    id: PropTypes.string
};

ValidationStatusPill.defaultProps = {
    status: 'UNVALIDATED',
    id: undefined
};

export default ValidationStatusPill;
