package org.jahia.community.centralcsp.notification;

import org.apache.commons.text.StringEscapeUtils;
import org.jahia.community.centralcsp.client.dto.CspViolation;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Canonical digest payload. Constructed once per job tick from the raw CentralCSP
 * data; every CSP-violation string is HTML-escaped here so downstream channels
 * never see raw untrusted content.
 */
public final class DigestPayload {

    private final String siteKey;
    private final String siteName;
    private final String applicationId;
    private final String applicationName;
    private final Instant windowFrom;
    private final Instant windowTo;
    private final int totalCount;
    private final List<CspViolation> escapedViolations;
    private final String linkBackUrl;
    private final boolean test;

    private DigestPayload(Builder b) {
        this.siteKey = b.siteKey;
        this.siteName = b.siteName;
        this.applicationId = b.applicationId;
        this.applicationName = b.applicationName;
        this.windowFrom = b.windowFrom;
        this.windowTo = b.windowTo;
        this.totalCount = b.totalCount;
        this.escapedViolations = Collections.unmodifiableList(b.escapedViolations);
        this.linkBackUrl = b.linkBackUrl;
        this.test = b.test;
    }

    public String getSiteKey() { return siteKey; }
    public String getSiteName() { return siteName; }
    public String getApplicationId() { return applicationId; }
    public String getApplicationName() { return applicationName; }
    public Instant getWindowFrom() { return windowFrom; }
    public Instant getWindowTo() { return windowTo; }
    public int getTotalCount() { return totalCount; }
    public List<CspViolation> getEscapedViolations() { return escapedViolations; }
    public String getLinkBackUrl() { return linkBackUrl; }
    public boolean isTest() { return test; }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private String siteKey;
        private String siteName;
        private String applicationId;
        private String applicationName;
        private Instant windowFrom;
        private Instant windowTo;
        private int totalCount;
        private final List<CspViolation> escapedViolations = new ArrayList<>();
        private String linkBackUrl;
        private boolean test;

        public Builder siteKey(String v) { this.siteKey = v; return this; }
        // SEC-001: HTML-escape siteName/applicationName before storing; they
        // are substituted directly into the HTML email body without further escaping.
        public Builder siteName(String v) { this.siteName = htmlEscape(v); return this; }
        public Builder applicationId(String v) { this.applicationId = stripControl(v); return this; }
        public Builder applicationName(String v) { this.applicationName = htmlEscape(v); return this; }
        public Builder windowFrom(Instant v) { this.windowFrom = v; return this; }
        public Builder windowTo(Instant v) { this.windowTo = v; return this; }
        public Builder totalCount(int v) { this.totalCount = v; return this; }
        // SEC-001: Validate link URL scheme. Reject javascript:/data:/vbscript: etc.
        // Only allow http(s) or relative paths (path-only URLs starting with '/').
        public Builder linkBackUrl(String v) { this.linkBackUrl = sanitizeLinkUrl(v); return this; }
        public Builder test(boolean v) { this.test = v; return this; }

        /** Adds a violation, HTML-escaping every untrusted string. */
        public Builder addViolation(CspViolation raw) {
            CspViolation v = new CspViolation();
            v.id = stripControl(raw.id);
            v.application = stripControl(raw.application);
            v.policy = htmlEscape(raw.policy);
            v.documentURI = htmlEscape(raw.documentURI);
            v.documentOrigin = htmlEscape(raw.documentOrigin);
            v.blockedURI = htmlEscape(raw.blockedURI);
            v.blockedOrigin = htmlEscape(raw.blockedOrigin);
            v.directive = htmlEscape(raw.directive);
            v.disposition = htmlEscape(raw.disposition);
            v.statusCode = raw.statusCode;
            v.browserName = htmlEscape(raw.browserName);
            v.browserVersion = htmlEscape(raw.browserVersion);
            v.browserPlatform = htmlEscape(raw.browserPlatform);
            v.createdAt = stripControl(raw.createdAt);
            escapedViolations.add(v);
            return this;
        }

        public DigestPayload build() {
            return new DigestPayload(this);
        }
    }

    public static String htmlEscape(String s) {
        if (s == null) return null;
        return StringEscapeUtils.escapeHtml4(stripControl(s));
    }

    /**
     * SEC-001: Sanitizes a link URL for safe HTML href insertion. Only http(s)
     * absolute URLs and relative path URLs (starting with '/') are accepted;
     * anything else (e.g. javascript:, data:, vbscript:) returns null.
     * The returned value is HTML-attribute-escaped.
     */
    public static String sanitizeLinkUrl(String url) {
        if (url == null) return null;
        String s = stripControl(url).trim();
        if (s.isEmpty()) return "";
        String lower = s.toLowerCase(java.util.Locale.ROOT);
        boolean ok = lower.startsWith("https://") || lower.startsWith("http://") || s.startsWith("/");
        if (!ok) return "";
        return StringEscapeUtils.escapeHtml4(s);
    }

    /** Strips CR/LF and other control characters that could be used to inject headers or break formats. */
    public static String stripControl(String s) {
        if (s == null) return null;
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 0x20 || c == '\t') {
                out.append(c);
            }
        }
        return out.toString();
    }
}
