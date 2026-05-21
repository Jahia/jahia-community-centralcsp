package org.jahia.community.centralcsp.notification;

import okhttp3.HttpUrl;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Server-side request forgery guard for outbound webhook/Slack URLs.
 *
 * <p>Rejects:
 * <ul>
 *  <li>non-{@code https} schemes</li>
 *  <li>private/loopback/link-local/multicast/broadcast IPs (v4 + v6)</li>
 *  <li>{@code localhost}, {@code *.local}, {@code *.internal}, AWS/GCP metadata literals</li>
 * </ul>
 * Each redirect MUST be re-validated by callers.
 *
 * <p><b>Dev-mode test escape hatch.</b> To allow integration tests to deliver to
 * on-network sinks (WireMock, MailPit, …) whose addresses resolve to RFC1918 space,
 * the private-IP check (only) is bypassed for hosts in the comma-separated
 * system/OSGi property {@code org.jahia.community.centralcsp.testHostsAllowlist}
 * ONLY when the JVM is started with {@code -Djahia.module.dev=true}. Both gates
 * are required: production deployments never set {@code jahia.module.dev=true},
 * so the override is impossible there. Scheme (HTTPS-only in prod) and DNS-failure
 * checks still run. For test convenience, when the dev-mode bypass triggers for
 * a host literal, the {@code https} scheme requirement is relaxed too — without
 * this, in-cluster {@code http://wiremock:8080} would still be rejected.
 */
public final class SsrfGuard {

    /** System property: comma-separated host names allowed to bypass the private-IP and scheme guards in dev mode. */
    public static final String TEST_HOSTS_ALLOWLIST_PROPERTY = "org.jahia.community.centralcsp.testHostsAllowlist";
    /** System property gating ALL escape hatches; mirrors Jahia's standard dev-mode flag. */
    public static final String DEV_MODE_PROPERTY = "jahia.module.dev";

    private SsrfGuard() {
    }

    /**
     * Returns true if dev-mode is on AND the host appears in the comma-separated allowlist.
     * Returns false in production (where {@code jahia.module.dev} is unset/false), regardless
     * of the allowlist contents.
     */
    public static boolean isDevAllowlistedHost(String host) {
        if (host == null || host.isEmpty()) return false;
        if (!"true".equalsIgnoreCase(System.getProperty(DEV_MODE_PROPERTY))) return false;
        String list = System.getProperty(TEST_HOSTS_ALLOWLIST_PROPERTY);
        if (list == null || list.isEmpty()) return false;
        String h = host.toLowerCase(Locale.ROOT);
        for (String entry : list.split(",")) {
            if (h.equals(entry.trim().toLowerCase(Locale.ROOT))) return true;
        }
        return false;
    }

    public static final String REASON_SCHEME = "scheme_not_allowed";
    public static final String REASON_HOST_LITERAL = "host_not_allowed";
    public static final String REASON_PRIVATE_IP = "private_ip";
    public static final String REASON_INVALID_URL = "invalid_url";
    public static final String REASON_DNS = "dns_failure";

    public static final class SsrfBlockedException extends Exception {
        private final String reason;
        public SsrfBlockedException(String reason) {
            super(reason);
            this.reason = reason;
        }
        public String getReason() { return reason; }
    }

    /**
     * Validates the URL and returns the parsed {@link HttpUrl} for use by callers.
     * @throws SsrfBlockedException if the URL or its resolved host is forbidden.
     */
    public static HttpUrl validate(String url) throws SsrfBlockedException {
        if (url == null || url.isEmpty()) {
            throw new SsrfBlockedException(REASON_INVALID_URL);
        }
        HttpUrl parsed = HttpUrl.parse(url);
        if (parsed == null) {
            throw new SsrfBlockedException(REASON_INVALID_URL);
        }
        String host = parsed.host().toLowerCase(Locale.ROOT);
        boolean devAllow = isDevAllowlistedHost(host);
        if (!devAllow && !"https".equalsIgnoreCase(parsed.scheme())) {
            throw new SsrfBlockedException(REASON_SCHEME);
        }
        if (isForbiddenHostLiteral(host)) {
            throw new SsrfBlockedException(REASON_HOST_LITERAL);
        }
        InetAddress[] resolved;
        try {
            resolved = InetAddress.getAllByName(host);
        } catch (UnknownHostException e) {
            throw new SsrfBlockedException(REASON_DNS);
        }
        for (InetAddress addr : resolved) {
            if (isForbiddenAddress(addr) && !devAllow) {
                throw new SsrfBlockedException(REASON_PRIVATE_IP);
            }
        }
        return parsed;
    }

    /**
     * SEC-005: Single-resolution DNS pinning helper. Resolves the host, filters
     * forbidden addresses, and returns the remaining safe addresses. The caller
     * (an OkHttp {@code Dns} implementation) hands these back to OkHttp, which
     * connects to one of them — eliminating the TOCTOU window between
     * validation-time resolution and connect-time resolution (DNS rebinding).
     *
     * @throws SsrfBlockedException if the host fails literal/scheme checks or
     *   no safe IPs remain.
     */
    public static List<InetAddress> safeResolve(String host) throws SsrfBlockedException {
        if (host == null || host.isEmpty()) {
            throw new SsrfBlockedException(REASON_INVALID_URL);
        }
        String h = host.toLowerCase(Locale.ROOT);
        if (isForbiddenHostLiteral(h)) {
            throw new SsrfBlockedException(REASON_HOST_LITERAL);
        }
        InetAddress[] all;
        try {
            all = InetAddress.getAllByName(h);
        } catch (UnknownHostException e) {
            throw new SsrfBlockedException(REASON_DNS);
        }
        boolean devAllow = isDevAllowlistedHost(h);
        List<InetAddress> safe = new ArrayList<>(all.length);
        for (InetAddress addr : all) {
            if (devAllow || !isForbiddenAddress(addr)) {
                safe.add(addr);
            }
        }
        if (safe.isEmpty()) {
            throw new SsrfBlockedException(REASON_PRIVATE_IP);
        }
        return safe;
    }

    private static boolean isForbiddenHostLiteral(String host) {
        if (host == null || host.isEmpty()) {
            return true;
        }
        if ("localhost".equals(host)) return true;
        if (host.endsWith(".local")) return true;
        if (host.endsWith(".internal")) return true;
        if ("metadata.google.internal".equals(host)) return true;
        if ("169.254.169.254".equals(host)) return true;
        return false;
    }

    private static boolean isForbiddenAddress(InetAddress addr) {
        if (addr.isAnyLocalAddress()) return true;
        if (addr.isLoopbackAddress()) return true;
        if (addr.isLinkLocalAddress()) return true;
        if (addr.isSiteLocalAddress()) return true; // RFC1918 v4
        if (addr.isMulticastAddress()) return true;
        byte[] b = addr.getAddress();
        // SEC-007: IPv4-mapped IPv6 (::ffff:a.b.c.d) — unwrap and re-check the v4 portion.
        if (b.length == 16) {
            boolean isMapped = true;
            for (int i = 0; i < 10; i++) {
                if (b[i] != 0) { isMapped = false; break; }
            }
            if (isMapped && (b[10] & 0xFF) == 0xFF && (b[11] & 0xFF) == 0xFF) {
                byte[] v4 = Arrays.copyOfRange(b, 12, 16);
                if (isForbiddenV4Bytes(v4)) return true;
            }
        }
        if (b.length == 4 && isForbiddenV4Bytes(b)) return true;
        // IPv6 ULA fc00::/7
        if (b.length == 16 && (b[0] & 0xFE) == 0xFC) {
            return true;
        }
        return false;
    }

    /** SEC-007: Additional IPv4 byte-level checks for ranges not covered by JDK helpers. */
    private static boolean isForbiddenV4Bytes(byte[] b) {
        int o0 = b[0] & 0xFF;
        int o1 = b[1] & 0xFF;
        int o2 = b[2] & 0xFF;
        // Broadcast 255.255.255.255
        if (o0 == 255 && o1 == 255 && o2 == 255 && (b[3] & 0xFF) == 255) return true;
        // 0.0.0.0/8 — entire block routes to local host on Linux.
        if (o0 == 0) return true;
        // RFC 6598 100.64.0.0/10 (carrier-grade NAT)
        if (o0 == 100 && (o1 & 0xC0) == 0x40) return true;
        // RFC 2544 benchmarking 198.18.0.0/15
        if (o0 == 198 && (o1 & 0xFE) == 18) return true;
        // RFC 5737 TEST-NET ranges
        if (o0 == 192 && o1 == 0 && o2 == 2) return true;       // 192.0.2.0/24
        if (o0 == 198 && o1 == 51 && o2 == 100) return true;    // 198.51.100.0/24
        if (o0 == 203 && o1 == 0 && o2 == 113) return true;     // 203.0.113.0/24
        return false;
    }
}
