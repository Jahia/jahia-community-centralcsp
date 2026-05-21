import React, {useEffect, useRef, useState} from 'react';
import {useTranslation} from 'react-i18next';
import {useQuery} from '@apollo/client';
import {Tab, TabItem} from '@jahia/moonstone';
import LiveRegionProvider from './components/LiveRegions';
import SettingsTab from './SettingsTab';
import ViolationsTab from './ViolationsTab';
import {GET_CENTRALCSP_SETTINGS} from './gql/queries';

/*
 * Top-level admin route.
 *
 * - Extracts siteKey from match params or contextJsParameters (mirror securitytxt).
 * - Sets document.title per siteKey (M-07, ACCESSIBILITY.md §3 + §9).
 * - Mounts LiveRegions provider so all children share the same regions.
 * - Reads `?tab=` from URL as the single source of truth for active tab
 *   (ACCESSIBILITY.md §2). Updating the tab uses history.replaceState so
 *   browser back-button is not polluted.
 * - On tab change, moves focus to the active panel's <h2 tabindex="-1">.
 *
 * Note: the tablist is rendered with Moonstone <Tab>/<TabItem> so visual
 * styling (selected state, focus ring, typography) matches the rest of the
 * Jahia admin shell. Moonstone <Tab> renders role="tablist" and <TabItem>
 * renders role="tab" + aria-selected; all our additional semantics
 * (aria-controls, id, tabIndex, onKeyDown, ref) are forwarded via prop
 * spread so the roving-tabindex + arrow/Home/End contract documented in
 * ACCESSIBILITY.md §2 is unchanged. The <tabpanel> markup below stays
 * hand-written.
 */
function readTabFromUrl() {
    try {
        const sp = new URLSearchParams(window.location.search);
        const t = sp.get('tab');
        return t === 'violations' ? 'violations' : 'settings';
    } catch (e) {
        return 'settings';
    }
}

function writeTabToUrl(tab) {
    try {
        const url = new URL(window.location.href);
        url.searchParams.set('tab', tab);
        window.history.replaceState({}, '', url.toString());
    } catch (e) {
        // ignore (SSR / very old browser)
    }
}

const TABS = [
    {key: 'settings', labelKey: 'tab.settings'},
    {key: 'violations', labelKey: 'tab.violations'}
];

function CentralCspRoute(props) {
    const {t} = useTranslation('jahia-community-centralcsp');
    const siteKey =
        (props.match && props.match.params && props.match.params.siteKey) ||
        (typeof window !== 'undefined' && window.contextJsParameters && window.contextJsParameters.siteKey);

    const [activeTab, setActiveTab] = useState(readTabFromUrl());
    const headingRef = useRef(null);
    const tabRefs = useRef({});

    // M-07 - document.title per siteKey.
    useEffect(() => {
        if (!siteKey) {
            return undefined;
        }

        const prev = document.title;
        document.title = `CentralCSP - ${siteKey} - Jahia Administration`;
        return () => {
            document.title = prev;
        };
    }, [siteKey]);

    // On tab change: write URL + focus the panel heading.
    useEffect(() => {
        writeTabToUrl(activeTab);
        // Defer focus to after the panel renders.
        const id = setTimeout(() => {
            if (headingRef.current) {
                headingRef.current.focus();
            }
        }, 0);
        return () => clearTimeout(id);
    }, [activeTab]);

    // Bare-bones settings query (used by ViolationsTab empty state).
    const {data: settingsData} = useQuery(GET_CENTRALCSP_SETTINGS, {
        variables: {siteKey},
        skip: !siteKey
    });
    const settings = (settingsData && settingsData.centralCspSettings) || null;

    if (!siteKey) {
        return <div role="alert">{t('errors.noSite')}</div>;
    }

    const handleTabKeyDown = (e, idx) => {
        if (e.key === 'ArrowRight' || e.key === 'ArrowLeft') {
            e.preventDefault();
            const dir = e.key === 'ArrowRight' ? 1 : -1;
            const nextIdx = (idx + dir + TABS.length) % TABS.length;
            const nextKey = TABS[nextIdx].key;
            const ref = tabRefs.current[nextKey];
            if (ref) {
                ref.focus();
            }

            setActiveTab(nextKey);
        } else if (e.key === 'Home') {
            e.preventDefault();
            setActiveTab(TABS[0].key);
            const ref = tabRefs.current[TABS[0].key];
            if (ref) {
                ref.focus();
            }
        } else if (e.key === 'End') {
            e.preventDefault();
            setActiveTab(TABS[TABS.length - 1].key);
            const ref = tabRefs.current[TABS[TABS.length - 1].key];
            if (ref) {
                ref.focus();
            }
        }
    };

    return (
        <LiveRegionProvider>
            <div>
                <Tab aria-label={t('tab.listLabel')}>
                    {TABS.map((tab, idx) => {
                        const selected = activeTab === tab.key;
                        return (
                            <TabItem
                                key={tab.key}
                                ref={el => {
                                    tabRefs.current[tab.key] = el;
                                }}
                                id={`ccsp-tab-${tab.key}`}
                                label={t(tab.labelKey)}
                                isSelected={selected}
                                aria-controls={`ccsp-panel-${tab.key}`}
                                tabIndex={selected ? 0 : -1}
                                onClick={() => setActiveTab(tab.key)}
                                onKeyDown={e => handleTabKeyDown(e, idx)}
                            />
                        );
                    })}
                </Tab>

                {/* Each tabpanel exists; inactive ones are hidden so AT removes
                    their controls and Apollo queries inside them don't fire. */}
                <div
                    role="tabpanel"
                    id="ccsp-panel-settings"
                    aria-labelledby="ccsp-tab-settings"
                    tabIndex={-1}
                    hidden={activeTab !== 'settings'}
                >
                    {activeTab === 'settings' && (
                        <SettingsTab siteKey={siteKey} panelHeadingRef={headingRef}/>
                    )}
                </div>
                <div
                    role="tabpanel"
                    id="ccsp-panel-violations"
                    aria-labelledby="ccsp-tab-violations"
                    tabIndex={-1}
                    hidden={activeTab !== 'violations'}
                >
                    {activeTab === 'violations' && (
                        <ViolationsTab
                            siteKey={siteKey}
                            panelHeadingRef={headingRef}
                            hasApiKey={Boolean(settings && settings.hasApiKey)}
                            applicationId={settings && settings.applicationId}
                            onGoToSettings={() => setActiveTab('settings')}
                        />
                    )}
                </div>
            </div>
        </LiveRegionProvider>
    );
}

export default CentralCspRoute;
