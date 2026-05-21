package org.jahia.community.centralcsp;

/** Module-wide constants. */
public final class CentralCspConstants {

    private CentralCspConstants() {
    }

    public static final String MODULE_KEY = "centralcsp";
    public static final String NODETYPE_SETTINGS = "jnt:centralCspSettings";
    public static final String PERMISSION = "siteAdminCentralCsp";

    public static final String DEFAULT_API_BASE_URL = "https://api.centralcsp.com";
    public static final String API_BASE_URL_OVERRIDE_PROPERTY = "org.jahia.community.centralcsp.apiBaseUrl";
    public static final String DEV_MODE_PROPERTY = "jahia.module.dev";
    /**
     * Dev-mode-only system property. When set together with
     * {@code jahia.module.dev=true}, outbound webhook deliveries whose host
     * appears in {@link org.jahia.community.centralcsp.notification.SsrfGuard#TEST_HOSTS_ALLOWLIST_PROPERTY}
     * are rewritten to {@code http://<host>:<port>} so that integration test
     * targets (WireMock, …) which cannot serve TLS on the configured port still
     * receive the request. Production never sets {@code jahia.module.dev=true},
     * so this override is impossible there.
     */
    public static final String DEV_WEBHOOK_PORT_PROPERTY = "org.jahia.community.centralcsp.testWebhookPort";

    public static final int DEFAULT_HTTP_TIMEOUT_SECONDS = 15;
    public static final int PROBE_TIMEOUT_SECONDS = 10;
    public static final int DELIVERY_CONNECT_TIMEOUT_SECONDS = 10;
    public static final int DELIVERY_READ_TIMEOUT_SECONDS = 30;

    public static final String DEFAULT_DIGEST_CRON = "0 0 8 * * ?";
    public static final long MIN_DIGEST_INTERVAL_SECONDS = 900L;

    public static final String JOB_GROUP = "CentralCspDigest";
    public static final String JOB_NAME_PREFIX = "CentralCspDigestJob-";

    public static final int MAX_VIOLATIONS_PER_DIGEST = 1000;
    public static final int MAX_VIOLATIONS_IN_EMAIL_BODY = 100;
    public static final int MAX_VIOLATIONS_IN_SLACK = 10;
    public static final int MAX_ERROR_MSG_LENGTH = 500;
    public static final int MAX_RESPONSE_BYTES = 64 * 1024;
    public static final int MAX_REDIRECTS = 3;

    public static final String JOB_DATA_SITE_KEY = "siteKey";

    public static final String CHANNEL_EMAIL = "email";
    public static final String CHANNEL_WEBHOOK = "webhook";
    public static final String CHANNEL_SLACK = "slack";

    public static final String SLACK_WEBHOOK_PREFIX = "https://hooks.slack.com/services/";

    public static final String STATUS_UNVALIDATED = "UNVALIDATED";
    public static final String STATUS_OK = "OK";
    public static final String STATUS_UNAUTHORIZED = "UNAUTHORIZED";
    public static final String STATUS_UNREACHABLE = "UNREACHABLE";

    public static final String DIGEST_STATUS_SUCCESS = "success";
    public static final String DIGEST_STATUS_PARTIAL = "partial";
    public static final String DIGEST_STATUS_FAILURE = "failure";
    public static final String DIGEST_STATUS_EMPTY = "empty";

    public static final String GQL_ERROR_INVALID_API_KEY = "INVALID_API_KEY";
    public static final String GQL_ERROR_WEBHOOK_URL_NOT_ALLOWED = "WEBHOOK_URL_NOT_ALLOWED";
    public static final String GQL_ERROR_INVALID_CRON = "INVALID_CRON";
    public static final String GQL_ERROR_INVALID_RECIPIENT = "INVALID_RECIPIENT";
    public static final String GQL_ERROR_ACCESS_DENIED = "ACCESS_DENIED";
    public static final String GQL_ERROR_INVALID_ID = "INVALID_ID";
}
