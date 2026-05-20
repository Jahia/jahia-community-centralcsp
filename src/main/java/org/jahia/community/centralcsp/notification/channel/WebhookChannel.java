package org.jahia.community.centralcsp.notification.channel;

import com.fasterxml.jackson.databind.ObjectMapper;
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
        this.client = new OkHttpClient.Builder()
                .connectTimeout(CentralCspConstants.DELIVERY_CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .readTimeout(CentralCspConstants.DELIVERY_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .followRedirects(false)
                .followSslRedirects(false)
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

        byte[] body = buildBody(payload, settings);
        long timestamp = Instant.now().getEpochSecond();
        String sig = hmacSha256Hex(settings.getWebhookSecret(), timestamp + "." + new String(body, StandardCharsets.UTF_8));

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
        Request current = initial;
        for (int hop = 0; hop <= CentralCspConstants.MAX_REDIRECTS; hop++) {
            try (Response resp = client.newCall(current).execute()) {
                int code = resp.code();
                if (code >= 300 && code < 400) {
                    String loc = resp.header("Location");
                    if (loc == null) {
                        throw new DeliveryException("redirect_without_location:" + code, code, null);
                    }
                    HttpUrl next;
                    try {
                        next = SsrfGuard.validate(loc);
                    } catch (SsrfGuard.SsrfBlockedException e) {
                        throw new DeliveryException("redirect_blocked:" + e.getReason(), code, null);
                    }
                    current = current.newBuilder().url(next).build();
                    continue;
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
        throw new DeliveryException("too_many_redirects");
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

    private static String hmacSha256Hex(String secret, String input) throws DeliveryException {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] out = mac.doFinal(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(out.length * 2);
            for (byte b : out) {
                sb.append(String.format(Locale.ROOT, "%02x", b & 0xff));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new DeliveryException("hmac_failed");
        }
    }

    private static String safeBodySnippet(Response resp) {
        try {
            ResponseBody body = resp.body();
            if (body == null) return "";
            byte[] bytes = body.bytes();
            int len = Math.min(bytes.length, 200);
            return new String(bytes, 0, len, StandardCharsets.UTF_8)
                    .replaceAll("[\\r\\n]", " ");
        } catch (Exception e) {
            return "";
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
