import React, {useEffect, useRef, useState} from 'react';
import PropTypes from 'prop-types';
import {useTranslation} from 'react-i18next';
import {Button, Field, Input, Typography} from '@jahia/moonstone';
import styles from '../styles/CentralCsp.module.scss';

/*
 * ACCESSIBILITY.md §4.2 + §4.9 + §4.10 - masked-write-only field pattern.
 *
 * Two visual states:
 *   (a) hasValue=false → password input visible, accepts a new value
 *   (b) hasValue=true  → "Set, press Replace to change" + Replace button.
 *                         Clicking Replace swaps to (a) AND moves focus
 *                         into the newly-rendered input.
 *
 * The raw value is never re-rendered - caller only ever knows mask + hasValue.
 */
export function SecretField({
    id,
    label,
    hint,
    hasValue,
    mask,
    value,
    onChange,
    onClear,
    placeholder,
    errorId,
    error,
    required
}) {
    const {t} = useTranslation('jahia-community-centralcsp');
    const [editing, setEditing] = useState(!hasValue);
    const inputRef = useRef(null);
    const justReplacedRef = useRef(false);

    // When the server confirms hasValue flipped, sync the edit state.
    useEffect(() => {
        if (!hasValue) {
            setEditing(true);
        }
    }, [hasValue]);

    // Move focus to the input after pressing Replace.
    useEffect(() => {
        if (editing && justReplacedRef.current && inputRef.current) {
            inputRef.current.focus();
            justReplacedRef.current = false;
        }
    }, [editing]);

    const hintId = hint ? `${id}-hint` : null;
    const describedBy = [hintId, error ? errorId : null].filter(Boolean).join(' ') || undefined;

    if (hasValue && !editing) {
        return (
            <div className={styles.ccsp_secret_field}>
                <Field label={label} id={`${id}-display`}>
                    <div className={styles.ccsp_secret_set}>
                        <Typography
                            component="span"
                            variant="caption"
                            id={`${id}-display`}
                            className={styles.ccsp_secret_mask}
                        >
                            {mask || t('label.secretSet')}
                        </Typography>
                        <Button
                            type="button"
                            label={t('label.replace')}
                            variant="secondary"
                            size="small"
                            onClick={() => {
                                justReplacedRef.current = true;
                                setEditing(true);
                            }}
                        />
                        {onClear && (
                            <Button
                                type="button"
                                label={t('label.clear')}
                                variant="ghost"
                                size="small"
                                onClick={onClear}
                            />
                        )}
                    </div>
                </Field>
                {hint && (
                    <Typography component="span" variant="caption" id={hintId} className={styles.ccsp_hint}>
                        {hint}
                    </Typography>
                )}
            </div>
        );
    }

    return (
        <div className={styles.ccsp_secret_field}>
            <Field label={label} id={id}>
                <Input
                    ref={inputRef}
                    id={id}
                    type="password"
                    value={value || ''}
                    placeholder={placeholder}
                    autoComplete="off"
                    aria-required={required ? 'true' : undefined}
                    aria-invalid={error ? 'true' : undefined}
                    aria-describedby={describedBy}
                    onChange={e => onChange(e.target.value)}
                />
            </Field>
            {hint && (
                <Typography component="span" variant="caption" id={hintId} className={styles.ccsp_hint}>
                    {hint}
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

SecretField.propTypes = {
    id: PropTypes.string.isRequired,
    label: PropTypes.string.isRequired,
    hint: PropTypes.string,
    hasValue: PropTypes.bool,
    mask: PropTypes.string,
    value: PropTypes.string,
    onChange: PropTypes.func.isRequired,
    onClear: PropTypes.func,
    placeholder: PropTypes.string,
    errorId: PropTypes.string,
    error: PropTypes.string,
    required: PropTypes.bool
};

SecretField.defaultProps = {
    hasValue: false,
    mask: null,
    value: '',
    hint: null,
    onClear: null,
    placeholder: '',
    errorId: null,
    error: null,
    required: false
};

export default SecretField;
