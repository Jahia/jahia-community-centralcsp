import React, {useState} from 'react';
import PropTypes from 'prop-types';
import styles from '../styles/CentralCsp.module.scss';
import ChannelStatusBadge from './ChannelStatusBadge';

/*
 * ACCESSIBILITY.md §4.6 — disclosure pattern, with the per-channel enable
 * toggle rendered as a SIBLING of the disclosure button (NEVER nested).
 *
 * - The disclosure <button>'s accessible name is the channel name only.
 * - Panel is removed from a11y tree when collapsed (hidden attribute).
 * - Card never auto-expands/collapses in response to the toggle (§4.7).
 *
 * The enable toggle is provided by the parent via the `enableToggle` slot
 * so that the parent fully owns the toggle's state and label.
 */
export function ChannelCard({
    id,
    name,
    statusLabel,
    enableToggle,
    children,
    defaultExpanded,
    badgeStatus,
    badgeLastDeliveryAt
}) {
    const [expanded, setExpanded] = useState(Boolean(defaultExpanded));
    const headingId = `${id}-heading`;
    const panelId = `${id}-panel`;

    return (
        <section
            aria-labelledby={headingId}
            className={`${styles.ccsp_card} ${expanded ? styles.ccsp_card__expanded : ''}`}
        >
            <div className={styles.ccsp_card_header}>
                <h4 id={headingId} className={styles.ccsp_card_heading}>
                    <button
                        type="button"
                        aria-expanded={expanded}
                        aria-controls={panelId}
                        className={styles.ccsp_card_toggle}
                        onClick={() => setExpanded(prev => !prev)}
                    >
                        <span aria-hidden="true" className={styles.ccsp_chevron}>
                            {expanded ? '▾' : '▸'}
                        </span>
                        {name}
                    </button>
                </h4>
                {/* SIBLING of disclosure button — never nested inside it (§4.6) */}
                <div className={styles.ccsp_card_header_meta}>
                    {statusLabel ? (
                        <span className={styles.ccsp_hint}>{statusLabel}</span>
                    ) : (
                        <ChannelStatusBadge
                            status={badgeStatus}
                            lastDeliveryAt={badgeLastDeliveryAt}
                        />
                    )}
                    {enableToggle}
                </div>
            </div>
            {/* hidden attribute (not display:none) so AT removes inner controls (§4.6) */}
            <div
                id={panelId}
                role="region"
                hidden={!expanded}
                className={styles.ccsp_card_panel}
            >
                {children}
            </div>
        </section>
    );
}

ChannelCard.propTypes = {
    id: PropTypes.string.isRequired,
    name: PropTypes.string.isRequired,
    statusLabel: PropTypes.string,
    enableToggle: PropTypes.node,
    children: PropTypes.node,
    defaultExpanded: PropTypes.bool,
    badgeStatus: PropTypes.string,
    badgeLastDeliveryAt: PropTypes.string
};

ChannelCard.defaultProps = {
    statusLabel: null,
    enableToggle: null,
    children: null,
    defaultExpanded: false,
    badgeStatus: 'NEVER_RUN',
    badgeLastDeliveryAt: null
};

export default ChannelCard;
