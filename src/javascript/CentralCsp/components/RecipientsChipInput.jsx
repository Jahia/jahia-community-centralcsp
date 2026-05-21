import React, {useRef, useState} from 'react';
import PropTypes from 'prop-types';
import {useTranslation} from 'react-i18next';
import {Typography} from '@jahia/moonstone';
import styles from '../styles/CentralCsp.module.scss';
import {useLiveRegions} from './LiveRegions';

// RFC 5322 simplified — same shape as MailService server-side check accepts.
const EMAIL_RE = /^[^\s<>"]+@[^\s<>"@]+\.[^\s<>"@]+$/;

const COMMIT_KEYS = new Set(['Enter', ',', ';']);

/*
 * ACCESSIBILITY.md §4.8 — full keyboard contract for the chip input.
 *
 * - Container: role="group" with aria-labelledby + aria-describedby.
 * - Chip list: <ul role="list">; each chip is an <li> with a SEPARATE remove
 *   <button aria-label="{email}, remove recipient">. Chip itself is not a button.
 * - Commit: Enter, ',', ';', blur — all after RFC 5322 validation.
 * - Backspace on empty input removes last chip and moves focus to its remove
 *   button if any (or stays on input if list was empty).
 * - ArrowLeft from input moves focus to last chip's remove button.
 * - Arrows within the chip list step between chips.
 * - Duplicates rejected non-blockingly via polite announcement.
 * - Invalid emails: input keeps focus, aria-invalid="true", error span shown.
 */
export function RecipientsChipInput({
    value,
    onChange,
    fallbackHint,
    error,
    onErrorChange
}) {
    const {t} = useTranslation('jahia-community-centralcsp');
    const {announcePolite, announceAssertive} = useLiveRegions();
    const [draft, setDraft] = useState('');
    const inputRef = useRef(null);
    const chipRefs = useRef([]);

    const labelId = 'ccsp-recipients-label';
    const hintId = 'ccsp-recipients-hint';
    const errorId = 'ccsp-recipients-error';
    const inputId = 'ccsp-recipients-input';

    const focusChip = idx => {
        const ref = chipRefs.current[idx];
        if (ref) {
            ref.focus();
        }
    };

    const tryCommit = raw => {
        const email = (raw || '').trim();
        if (!email) {
            return false;
        }

        if (!EMAIL_RE.test(email)) {
            onErrorChange(t('errors.recipients.invalid'));
            announceAssertive(t('recipients.invalidAnnounce', {value: email}));
            return false;
        }

        if (value.includes(email)) {
            announcePolite(t('recipients.duplicateAnnounce', {value: email}));
            setDraft('');
            return true; // not an error
        }

        const next = [...value, email];
        onChange(next);
        onErrorChange(null);
        announcePolite(t('recipients.addedAnnounce', {value: email}));
        setDraft('');
        return true;
    };

    const removeAt = idx => {
        if (idx < 0 || idx >= value.length) {
            return;
        }

        const removed = value[idx];
        const next = value.filter((_, i) => i !== idx);
        onChange(next);
        announcePolite(t('recipients.removedAnnounce', {value: removed}));

        // Focus management — move to previous chip's remove btn, else to input.
        setTimeout(() => {
            if (next.length === 0) {
                if (inputRef.current) {
                    inputRef.current.focus();
                }
            } else {
                const targetIdx = Math.max(0, idx - 1);
                focusChip(targetIdx);
            }
        }, 0);
    };

    const handleInputKeyDown = e => {
        if (COMMIT_KEYS.has(e.key)) {
            e.preventDefault();
            tryCommit(draft);
            return;
        }

        if (e.key === 'Backspace' && draft === '' && value.length > 0) {
            e.preventDefault();
            removeAt(value.length - 1);
            return;
        }

        if (e.key === 'ArrowLeft' && draft === '' && value.length > 0) {
            e.preventDefault();
            focusChip(value.length - 1);
        }
    };

    const handleInputBlur = () => {
        if (draft.trim()) {
            tryCommit(draft);
        }
    };

    const handleChipKeyDown = (e, idx) => {
        if (e.key === 'ArrowLeft' && idx > 0) {
            e.preventDefault();
            focusChip(idx - 1);
        } else if (e.key === 'ArrowRight') {
            e.preventDefault();
            if (idx + 1 < value.length) {
                focusChip(idx + 1);
            } else if (inputRef.current) {
                inputRef.current.focus();
            }
        } else if (e.key === 'Delete' || e.key === 'Backspace') {
            e.preventDefault();
            removeAt(idx);
        }
    };

    const describedByParts = [
        value.length === 0 && fallbackHint ? hintId : null,
        error ? errorId : null
    ].filter(Boolean);

    return (
        <div
            role="group"
            aria-labelledby={labelId}
            aria-describedby={describedByParts.join(' ') || undefined}
            className={styles.ccsp_chip_group}
        >
            <label id={labelId} htmlFor={inputId} className={styles.ccsp_chip_label}>
                {t('label.digestRecipients')}
            </label>
            <ul role="list" aria-labelledby={labelId} className={styles.ccsp_chip_list}>
                {value.map((email, idx) => (
                    <li key={email} className={styles.ccsp_chip}>
                        <span className={styles.ccsp_chip_text}>{email}</span>
                        <button
                            ref={el => {
                                chipRefs.current[idx] = el;
                            }}
                            type="button"
                            className={styles.ccsp_chip_remove}
                            aria-label={t('label.removeRecipient', {email})}
                            onClick={() => removeAt(idx)}
                            onKeyDown={e => handleChipKeyDown(e, idx)}
                        >
                            <span aria-hidden="true">×</span>
                        </button>
                    </li>
                ))}
            </ul>
            <input
                ref={inputRef}
                id={inputId}
                type="email"
                inputMode="email"
                autoComplete="off"
                value={draft}
                placeholder={t('placeholder.recipient')}
                aria-invalid={error ? 'true' : undefined}
                className={styles.ccsp_chip_input}
                onChange={e => {
                    setDraft(e.target.value);
                    if (error) {
                        onErrorChange(null);
                    }
                }}
                onKeyDown={handleInputKeyDown}
                onBlur={handleInputBlur}
            />
            {value.length === 0 && fallbackHint && (
                <Typography component="span" variant="caption" id={hintId} className={styles.ccsp_hint}>
                    {fallbackHint}
                </Typography>
            )}
            {error && (
                <Typography component="span" variant="caption" id={errorId} className={styles.ccsp_error_msg}>
                    {error}
                </Typography>
            )}
        </div>
    );
}

RecipientsChipInput.propTypes = {
    value: PropTypes.arrayOf(PropTypes.string).isRequired,
    onChange: PropTypes.func.isRequired,
    fallbackHint: PropTypes.string,
    error: PropTypes.string,
    onErrorChange: PropTypes.func.isRequired
};

RecipientsChipInput.defaultProps = {
    fallbackHint: null,
    error: null
};

export default RecipientsChipInput;
