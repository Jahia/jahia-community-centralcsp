import React from 'react';
import PropTypes from 'prop-types';
import {useTranslation} from 'react-i18next';
import styles from '../styles/CentralCsp.module.scss';

/*
 * ACCESSIBILITY.md §4.3 — role="status" carries the validation state for the
 * API key. Icon shape differs per state (check / cross / warning / dash) so
 * colour is not the sole carrier of meaning. role MUST NOT change after mount.
 */
const STATE_TO_KEY = {
    OK: 'label.apiKeyValidationStatus.ok',
    UNAUTHORIZED: 'label.apiKeyValidationStatus.unauthorized',
    UNREACHABLE: 'label.apiKeyValidationStatus.unreachable',
    UNVALIDATED: 'label.apiKeyValidationStatus.unvalidated'
};

const STATE_TO_ICON = {
    OK: '✓', // check
    UNAUTHORIZED: '✗', // cross
    UNREACHABLE: '⚠', // warning
    UNVALIDATED: '—' // em dash
};

const STATE_TO_CLASS = {
    OK: 'ccsp_pill__ok',
    UNAUTHORIZED: 'ccsp_pill__unauthorized',
    UNREACHABLE: 'ccsp_pill__unreachable',
    UNVALIDATED: 'ccsp_pill__unvalidated'
};

export function ValidationStatusPill({status, id}) {
    const {t} = useTranslation('jahia-community-centralcsp');
    const safeStatus = STATE_TO_KEY[status] ? status : 'UNVALIDATED';
    const cls = STATE_TO_CLASS[safeStatus];

    return (
        <span
            id={id}
            role="status"
            className={`${styles.ccsp_pill} ${styles[cls]}`}
        >
            <span aria-hidden="true" className={styles.ccsp_pill_icon}>
                {STATE_TO_ICON[safeStatus]}
            </span>
            <span className={styles.ccsp_pill_text}>{t(STATE_TO_KEY[safeStatus])}</span>
        </span>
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
