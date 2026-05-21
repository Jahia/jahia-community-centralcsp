import React, {createContext, useCallback, useContext, useEffect, useRef, useState} from 'react';
import PropTypes from 'prop-types';
import styles from '../styles/CentralCsp.module.scss';

/*
 * ACCESSIBILITY.md §4.12 - two fixed-role live regions, mounted from first
 * render to last unmount. Roles are stamped ONCE in JSX; never change roles
 * post-mount (mirrors C-01 from SecurityTxtSettings).
 *
 * Provider exposes:
 *   announcePolite(msg)    - non-blocking notifications (save success, chip add/remove,
 *                            "Applications loaded - N items", channel test success, etc.)
 *   announceAssertive(msg) - blocking validation errors (INVALID_API_KEY, etc.) and
 *                            channel test failures.
 *
 * Each writer clears the region between events of the same value so AT
 * re-announces (§4.12 last rule).
 */

const LiveRegionContext = createContext({
    announcePolite: () => {},
    announceAssertive: () => {}
});

export function LiveRegionProvider({children}) {
    const [politeMessage, setPoliteMessage] = useState('');
    const [assertiveMessage, setAssertiveMessage] = useState('');
    const politeTimer = useRef(null);
    const assertiveTimer = useRef(null);

    useEffect(() => () => {
        if (politeTimer.current) {
            clearTimeout(politeTimer.current);
        }

        if (assertiveTimer.current) {
            clearTimeout(assertiveTimer.current);
        }
    }, []);

    const announcePolite = useCallback(msg => {
        // Clear first so identical consecutive messages re-trigger AT.
        setPoliteMessage('');
        if (politeTimer.current) {
            clearTimeout(politeTimer.current);
        }

        politeTimer.current = setTimeout(() => setPoliteMessage(msg), 50);
    }, []);

    const announceAssertive = useCallback(msg => {
        setAssertiveMessage('');
        if (assertiveTimer.current) {
            clearTimeout(assertiveTimer.current);
        }

        assertiveTimer.current = setTimeout(() => setAssertiveMessage(msg), 50);
    }, []);

    return (
        <LiveRegionContext.Provider value={{announcePolite, announceAssertive}}>
            {/* C-01: roles stamped at mount, never mutated post-mount */}
            <div
                role="status"
                aria-live="polite"
                aria-atomic="true"
                className={styles.ccsp_sr_only}
            >
                {politeMessage}
            </div>
            <div
                role="alert"
                aria-live="assertive"
                aria-atomic="true"
                className={styles.ccsp_sr_only}
            >
                {assertiveMessage}
            </div>
            {children}
        </LiveRegionContext.Provider>
    );
}

LiveRegionProvider.propTypes = {
    children: PropTypes.node
};

export function useLiveRegions() {
    return useContext(LiveRegionContext);
}

export default LiveRegionProvider;
