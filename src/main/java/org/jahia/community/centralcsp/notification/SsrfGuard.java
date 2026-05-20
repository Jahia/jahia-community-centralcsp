package org.jahia.community.centralcsp.notification;

import okhttp3.HttpUrl;

import java.net.InetAddress;
import java.net.UnknownHostException;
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
 */
public final class SsrfGuard {

    private SsrfGuard() {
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
        if (!"https".equalsIgnoreCase(parsed.scheme())) {
            throw new SsrfBlockedException(REASON_SCHEME);
        }
        String host = parsed.host().toLowerCase(Locale.ROOT);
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
            if (isForbiddenAddress(addr)) {
                throw new SsrfBlockedException(REASON_PRIVATE_IP);
            }
        }
        return parsed;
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
        // Broadcast 255.255.255.255
        if (b.length == 4 && (b[0] & 0xFF) == 255 && (b[1] & 0xFF) == 255
                && (b[2] & 0xFF) == 255 && (b[3] & 0xFF) == 255) {
            return true;
        }
        // RFC 6598 100.64.0.0/10 (carrier-grade NAT)
        if (b.length == 4 && (b[0] & 0xFF) == 100 && ((b[1] & 0xFF) & 0xC0) == 0x40) {
            return true;
        }
        // IPv6 ULA fc00::/7
        if (b.length == 16 && (b[0] & 0xFE) == 0xFC) {
            return true;
        }
        return false;
    }
}
