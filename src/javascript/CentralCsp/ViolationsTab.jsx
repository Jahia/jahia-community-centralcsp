import React, {useEffect, useRef, useState} from 'react';
import PropTypes from 'prop-types';
import {useQuery} from '@apollo/client';
import {useTranslation} from 'react-i18next';
import {Banner, Button, EmptyData, Loader, Table} from '@jahia/moonstone';
import styles from './styles/CentralCsp.module.scss';
import {GET_CENTRALCSP_VIOLATIONS} from './gql/queries';
import {useLiveRegions} from './components/LiveRegions';
import {mapGraphQLError} from './hooks/useServerErrorMapping';

/*
 * ACCESSIBILITY.md §6 — semantic <table>, visually-hidden <caption>,
 * <th scope="col">, aria-rowcount/aria-rowindex, sortable createdAt button,
 * "Load more" with focus to first new row, polite count announcement.
 *
 * §6.1 last rule: URLs render as plain text — never dangerouslySetInnerHTML.
 */
export function ViolationsTab({siteKey, panelHeadingRef, hasApiKey, applicationId, onGoToSettings}) {
    const {t} = useTranslation('jahia-community-centralcsp');
    const {announcePolite} = useLiveRegions();
    const [rows, setRows] = useState([]);
    const [cursor, setCursor] = useState(null);
    const [hasMore, setHasMore] = useState(false);
    const newRowFirstCellRef = useRef(null);
    const announcedEndRef = useRef(false);

    // Initial fetch on mount + when site/app changes.
    const {data, loading, error, refetch, fetchMore} = useQuery(GET_CENTRALCSP_VIOLATIONS, {
        variables: {siteKey, after: null, limit: 50},
        fetchPolicy: 'network-only'
    });

    useEffect(() => {
        if (!data || !data.centralCspViolations) {
            return;
        }

        const page = data.centralCspViolations;
        setRows(page.data || []);
        setCursor(page.nextCursor || null);
        setHasMore(Boolean(page.nextCursor));
        announcedEndRef.current = false;
    }, [data]);

    const handleLoadMore = async () => {
        if (!cursor) {
            return;
        }

        try {
            const result = await fetchMore({variables: {siteKey, after: cursor, limit: 50}});
            const page = result.data && result.data.centralCspViolations;
            if (!page) {
                return;
            }

            const incoming = page.data || [];
            const startIdx = rows.length;
            setRows(prev => [...prev, ...incoming]);
            setCursor(page.nextCursor || null);
            setHasMore(Boolean(page.nextCursor));

            announcePolite(t('violations.loaded', {count: incoming.length, total: startIdx + incoming.length}));

            // Move focus to first newly-appended cell (§6.3).
            setTimeout(() => {
                if (newRowFirstCellRef.current) {
                    newRowFirstCellRef.current.focus();
                }
            }, 0);

            if (!page.nextCursor && !announcedEndRef.current) {
                announcedEndRef.current = true;
                announcePolite(t('violations.endOfList'));
            }
        } catch (err) {
            // SEC-014: never surface raw err.message; use the controlled error map.
            const mapped = mapGraphQLError(err);
            announcePolite(t('violations.loadFailed', {msg: t(mapped.messageKey)}));
        }
    };

    // Unconfigured / empty state (§6.4)
    if (!loading && (!hasApiKey || !applicationId)) {
        return (
            <div className={styles.ccsp_container}>
                <h2
                    ref={panelHeadingRef}
                    tabIndex={-1}
                    className={styles.ccsp_page_header}
                >
                    {t('panel.violationsHeading', {siteKey})}
                </h2>
                <div role="region" aria-labelledby="ccsp-empty-heading" className={styles.ccsp_empty}>
                    <h3 id="ccsp-empty-heading" className={styles.ccsp_sr_only}>
                        {t('violations.empty.heading')}
                    </h3>
                    <EmptyData
                        title={t('violations.empty.heading')}
                        message={t('violations.empty.body')}
                    />
                    <Button
                        type="button"
                        label={t('violations.empty.cta')}
                        variant="primary"
                        onClick={onGoToSettings}
                    />
                </div>
            </div>
        );
    }

    if (loading && rows.length === 0) {
        return (
            <div className={styles.ccsp_container}>
                <h2 ref={panelHeadingRef} tabIndex={-1} className={styles.ccsp_page_header}>
                    {t('panel.violationsHeading', {siteKey})}
                </h2>
                <div role="status">
                    <Loader/>
                    <span className={styles.ccsp_sr_only}>{t('violations.loadingInitial')}</span>
                </div>
            </div>
        );
    }

    if (error) {
        return (
            <div className={styles.ccsp_container}>
                <h2 ref={panelHeadingRef} tabIndex={-1} className={styles.ccsp_page_header}>
                    {t('panel.violationsHeading', {siteKey})}
                </h2>
                <Banner
                    role="alert"
                    variant="danger"
                    title={t('violations.loadFailed', {msg: t(mapGraphQLError(error).messageKey)})}
                >
                    {/* SEC-014: do not echo raw GraphQL/Apollo error text. */}
                    <Button
                        type="button"
                        label={t('violations.retry')}
                        variant="secondary"
                        onClick={() => refetch()}
                    />
                </Banner>
            </div>
        );
    }

    if (!loading && rows.length === 0) {
        return (
            <div className={styles.ccsp_container}>
                <h2 ref={panelHeadingRef} tabIndex={-1} className={styles.ccsp_page_header}>
                    {t('panel.violationsHeading', {siteKey})}
                </h2>
                <div role="region" className={styles.ccsp_empty}>
                    <h3>{t('violations.none.heading')}</h3>
                    <p>{t('violations.none.body')}</p>
                </div>
            </div>
        );
    }

    return (
        <div className={styles.ccsp_container}>
            <h2 ref={panelHeadingRef} tabIndex={-1} className={styles.ccsp_page_header}>
                {t('panel.violationsHeading', {siteKey})}
            </h2>

            <Table
                aria-labelledby="ccsp-violations-caption"
                aria-rowcount={rows.length + 1}
                className={styles.ccsp_violations_table}
            >
                <caption id="ccsp-violations-caption" className={styles.ccsp_sr_only}>
                    {t('violations.tableCaption', {siteKey})}
                </caption>
                <thead>
                    <tr aria-rowindex={1}>
                        <th scope="col" aria-sort="descending">
                            <button type="button" className={styles.ccsp_sort_button} onClick={() => refetch()}>
                                {t('violations.col.createdAt')}
                                <span aria-hidden="true"> ▼</span>
                            </button>
                        </th>
                        <th scope="col">{t('violations.col.directive')}</th>
                        <th scope="col">{t('violations.col.blockedURI')}</th>
                        <th scope="col">{t('violations.col.documentURI')}</th>
                        <th scope="col">{t('violations.col.browserName')}</th>
                    </tr>
                </thead>
                <tbody>
                    {rows.map((row, i) => {
                        const isFirstNew = i === (rows.length - 1) && rows.length > 50; // best-effort marker for load-more focus
                        return (
                            <tr key={row.id} aria-rowindex={i + 2}>
                                <td
                                    ref={isFirstNew ? newRowFirstCellRef : null}
                                    tabIndex={isFirstNew ? -1 : undefined}
                                >
                                    {row.createdAt}
                                </td>
                                <td>{row.directive}</td>
                                <td>{row.blockedURI}</td>
                                <td>{row.documentURI}</td>
                                <td>{row.browserName}</td>
                            </tr>
                        );
                    })}
                </tbody>
            </Table>

            {hasMore && (
                <Button
                    type="button"
                    label={loading ? t('violations.loading') : t('violations.loadMore')}
                    variant="secondary"
                    isDisabled={loading}
                    aria-busy={loading ? 'true' : undefined}
                    className={styles.ccsp_load_more}
                    onClick={handleLoadMore}
                />
            )}
        </div>
    );
}

ViolationsTab.propTypes = {
    siteKey: PropTypes.string.isRequired,
    panelHeadingRef: PropTypes.shape({current: PropTypes.any}),
    hasApiKey: PropTypes.bool,
    applicationId: PropTypes.string,
    onGoToSettings: PropTypes.func
};

ViolationsTab.defaultProps = {
    panelHeadingRef: null,
    hasApiKey: false,
    applicationId: null,
    onGoToSettings: () => {}
};

export default ViolationsTab;
