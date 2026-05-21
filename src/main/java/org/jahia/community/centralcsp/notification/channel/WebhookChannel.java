package org.jahia.community.centralcsp.notification.channel;

import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.Dns;
import okhttp3.HttpUrl;
import okhttp3.Interceptor;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.apache.commons.lang3.StringUtils;
import org.jahia.community.centralcsp.CentralCspConstants;
import org.jahia.community.centralcsp.client.dto.CspViolation;
import org.jahia.community.centralcsp.notification.DeliveryException;
import org.jahia.community.centralcsp.notification.DeliveryResult;
import org.jahia.community.centralcsp.notification.DigestPayload;
import org.jahia.community.centralcsp.notification.NotificationChannel;
import org.jahia.community.centralcsp.notification.SsrfGuard;
import org.jahia.community.centralcsp.service.model.SiteSettings;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Outbound webhook channel: POSTs a single JSON digest to the configured URL,
 * signed with HMAC-SHA256 over {@code <timestamp>.<rawBody>} using {@code webhookSecret}.
 *
 * <p>SSRF guarded at request time AND on each redirect (max 3 redirects).</p>
 */
@Component(service = NotificationChannel.class, immediate = true)
public class WebhookChannel implements NotificationChannel {

    private static final Logger LOGGER = LoggerFactory.getLogger(WebhookChannel.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");

    private OkHttpClient client;

    @Activate
    void activate() {
        // SEC-008: Deliberate - no redirects for outbound channel deliveries.
        // Outbound webhook receivers should expose stable endpoints; refusing
        // redirects eliminates open-redirect / signed-payload-replay vectors.
        this.client = new OkHttpClient.Builder()
                .connectTimeout(CentralCspConstants.DELIVERY_CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .readTimeout(CentralCspConstants.DELIVERY_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .followRedirects(false)
                .followSslRedirects(false)
                // SEC-005: Pin DNS - single resolution, SSRF-filtered, fed to OkHttp.
                .dns(new SafeDns())
                .addInterceptor(new RedirectSsrfInterceptor())
                .build();
    }

    @Override
    public String name() { return CentralCspConstants.CHANNEL_WEBHOOK; }

    @Override
    public boolean isEnabled(SiteSettings s) {
        return s.isWebhookEnabled()
                && StringUtils.isNotBlank(s.getWebhookUrl())
                && StringUtils.isNotBlank(s.getWebhookSecret());
    }

    @Override
    public DeliveryResult deliver(DigestPayload payload, SiteSettings settings) throws DeliveryException {
        Instant start = Instant.now();
        long t0 = System.nanoTime();

        // Validate URL at delivery time (in case JCR was edited out-of-band).
        HttpUrl url;
        try {
            url = SsrfGuard.validate(settings.getWebhookUrl());
        } catch (SsrfGuard.SsrfBlockedException e) {
            throw new DeliveryException("url_blocked:" + e.getReason());
        }
        // Dev-mode test rewrite: integration test sinks (WireMock, …) typically
        // listen on a single non-TLS port that does not match the URL's implicit
        // port. When both jahia.module.dev=true AND the URL's host appears in the
        // dev hosts allowlist, redirect the delivery to http://<host>:<testPort>
        // (keeping the path/query intact). Both gates are required; production
        // never sets jahia.module.dev=true, so this is impossible there.
        url = devModeTestRewrite(url);

        byte[] body = buildBody(payload, settings);
        long timestamp = Instant.now().getEpochSecond();
        // SEC-004: Compute HMAC over a single byte[] to avoid String round-trip
        // (no encoding ambiguity, no extra heap retention of the body as String).
        String sig = hmacSha256Hex(settings.getWebhookSecret(), buildSigningInput(timestamp, body));

        Request req = new Request.Builder()
                .url(url)
                .header("Content-Type", "application/json; charset=utf-8")
                .header("Accept", "application/json")
                .header("User-Agent", "jahia-centralcsp/1.0")
                .header("X-CentralCSP-Event", payload.isTest() ? "digest.test" : "digest")
                .header("X-CentralCSP-Timestamp", Long.toString(timestamp))
                .header("X-CentralCSP-Signature", "t=" + timestamp + ",v1=" + sig)
                .post(RequestBody.create(body, JSON))
                .build();

        return executeWithRedirects(req, start, t0);
    }

    private DeliveryResult executeWithRedirects(Request initial, Instant start, long t0) throws DeliveryException {
        // SEC-008: Deliberate - no redirects for outbound channel deliveries.
        // A redirect would forward the signed JSON payload (HMAC-SHA256 over the body
        // with X-CentralCSP-Signature) to an attacker-chosen URL, enabling replay
        // against the legitimate receiver. Redirects are now treated as a failure.
        try (Response resp = client.newCall(initial).execute()) {
            int code = resp.code();
            if (code >= 300 && code < 400) {
                throw new DeliveryException("redirect_refused:" + code, code, null);
            }
            if (code >= 200 && code < 300) {
                return DeliveryResult.success(name(), start,
                        (System.nanoTime() - t0) / 1_000_000L, code);
            }
            String snippet = safeBodySnippet(resp);
            throw new DeliveryException("http_" + code + ":" + snippet, code, null);
        } catch (IOException e) {
            throw new DeliveryException("network_error", 0, e);
        }
    }

    /**
     * Rewrites the delivery URL to {@code http://<host>:<testPort>/<path>} when:
     * (1) {@code jahia.module.dev=true}, (2) the host is in the
     * {@code testHostsAllowlist}, and (3) {@code testWebhookPort} is set.
     * Otherwise returns the URL unchanged. Production never trips this branch.
     */
    private static HttpUrl devModeTestRewrite(HttpUrl url) {
        if (url == null) return null;
        if (!"true".equalsIgnoreCase(System.getProperty(CentralCspConstants.DEV_MODE_PROPERTY))) {
            return url;
        }
        if (!SsrfGuard.isDevAllowlistedHost(url.host())) {
            return url;
        }
        String portStr = System.getProperty(CentralCspConstants.DEV_WEBHOOK_PORT_PROPERTY);
        if (StringUtils.isBlank(portStr)) {
            return url;
        }
        int port;
        try {
            port = Integer.parseInt(portStr.trim());
        } catch (NumberFormatException e) {
            return url;
        }
        if (port <= 0 || port > 65535) {
            return url;
        }
        return url.newBuilder().scheme("http").port(port).build();
    }

    private byte[] buildBody(DigestPayload payload, SiteSettings settings) throws DeliveryException {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("version", 1);
        root.put("event", payload.isTest() ? "digest.test" : "digest");
        Map<String, Object> site = new LinkedHashMap<>();
        site.put("key", payload.getSiteKey());
        site.put("name", payload.getSiteName());
        root.put("site", site);
        Map<String, Object> app = new LinkedHashMap<>();
        app.put("id", payload.getApplicationId());
        app.put("name", payload.getApplicationName());
        root.put("application", app);
        Map<String, Object> window = new LinkedHashMap<>();
        window.put("from", payload.getWindowFrom() == null ? null : payload.getWindowFrom().toString());
        window.put("to", payload.getWindowTo() == null ? null : payload.getWindowTo().toString());
        root.put("window", window);

        List<Map<String, Object>> vios = new ArrayList<>();
        for (CspViolation v : payload.getEscapedViolations()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", v.id);
            m.put("createdAt", v.createdAt);
            m.put("directive", v.directive);
            m.put("blockedURI", v.blockedURI);
            m.put("documentURI", v.documentURI);
            m.put("blockedOrigin", v.blockedOrigin);
            m.put("documentOrigin", v.documentOrigin);
            m.put("browserName", v.browserName);
            m.put("browserVersion", v.browserVersion);
            m.put("browserPlatform", v.browserPlatform);
            m.put("policy", v.policy);
            m.put("disposition", v.disposition);
            m.put("statusCode", v.statusCode);
            vios.add(m);
        }
        root.put("violations", vios);
        root.put("count", payload.getTotalCount());
        root.put("link", payload.getLinkBackUrl());
        try {
            return MAPPER.writeValueAsBytes(root);
        } catch (IOException e) {
            throw new DeliveryException("payload_serialization_failed");
        }
    }

    private static byte[] buildSigningInput(long timestamp, byte[] body) {
        byte[] tsBytes = Long.toString(timestamp).getBytes(StandardCharsets.US_ASCII);
        byte[] out = new byte[tsBytes.length + 1 + body.length];
        System.arraycopy(tsBytes, 0, out, 0, tsBytes.length);
        out[tsBytes.length] = (byte) '.';
        System.arraycopy(body, 0, out, tsBytes.length + 1, body.length);
        return out;
    }

    private static String hmacSha256Hex(String secret, byte[] input) throws DeliveryException {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] out = mac.doFinal(input);
            StringBuilder sb = new StringBuilder(out.length * 2);
            for (byte b : out) {
                sb.append(String.format(Locale.ROOT, "%02x", b & 0xff));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new DeliveryException("hmac_failed");
        }
    }

    /**
     * SEC-012: Reads at most {@link CentralCspConstants#MAX_RESPONSE_BYTES} from the
     * response body and returns up to 200 chars with CR/LF stripped. A multi-GB body
     * from a hostile or misconfigured receiver no longer exhausts the JVM heap.
     */
    private static String safeBodySnippet(Response resp) {
        try {
            ResponseBody body = resp.body();
            if (body == null) return "";
            okio.BufferedSource src = body.source();
            src.request(CentralCspConstants.MAX_RESPONSE_BYTES);
            okio.Buffer head = src.getBuffer().clone();
            long n = Math.min(head.size(), CentralCspConstants.MAX_RESPONSE_BYTES);
            byte[] bytes = head.readByteArray(n);
            int len = Math.min(bytes.length, 200);
            return new String(bytes, 0, len, StandardCharsets.UTF_8)
                    .replaceAll("[\\r\\n]", " ");
        } catch (Exception e) {
            return "";
        }
    }

    /**
     * SEC-005: DNS pinning to eliminate the rebinding TOCTOU window. Resolves the
     * host once, filters out SSRF-forbidden addresses, and returns the remaining
     * safe addresses to OkHttp; the same list is used by both connect-time
     * resolution and the interceptor.
     */
    static final class SafeDns implements Dns {
        @Override
        public List<InetAddress> lookup(String hostname) throws UnknownHostException {
            try {
                return SsrfGuard.safeResolve(hostname);
            } catch (SsrfGuard.SsrfBlockedException e) {
                UnknownHostException up = new UnknownHostException("ssrf_blocked:" + e.getReason());
                up.initCause(e);
                throw up;
            }
        }
    }

    /** Defense-in-depth: also re-check the resolved address before the dispatch hits the network. */
    private static final class RedirectSsrfInterceptor implements Interceptor {
        @Override
        public Response intercept(Chain chain) throws IOException {
            Request req = chain.request();
            HttpUrl url = req.url();
            try {
                SsrfGuard.validate(url.toString());
            } catch (SsrfGuard.SsrfBlockedException e) {
                throw new IOException("ssrf_blocked:" + e.getReason());
            }
            return chain.proceed(req);
        }
    }
}
