package org.jahia.community.centralcsp.notification.channel;

import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.HttpUrl;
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

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Component(service = NotificationChannel.class, immediate = true)
public class SlackChannel implements NotificationChannel {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");
    private static final int SLACK_TEXT_MAX = 3000;

    private OkHttpClient client;

    @Activate
    void activate() {
        // SEC-008: Deliberate - no redirects for outbound channel deliveries.
        this.client = new OkHttpClient.Builder()
                .connectTimeout(CentralCspConstants.DELIVERY_CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .readTimeout(CentralCspConstants.DELIVERY_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .followRedirects(false)
                .followSslRedirects(false)
                // SEC-005: DNS pinning via the same SSRF-filtered resolver as WebhookChannel.
                .dns(new WebhookChannel.SafeDns())
                .build();
    }

    @Override
    public String name() { return CentralCspConstants.CHANNEL_SLACK; }

    @Override
    public boolean isEnabled(SiteSettings s) {
        return s.isSlackEnabled()
                && StringUtils.isNotBlank(s.getSlackWebhookUrl())
                && s.getSlackWebhookUrl().startsWith(CentralCspConstants.SLACK_WEBHOOK_PREFIX);
    }

    @Override
    public DeliveryResult deliver(DigestPayload payload, SiteSettings settings) throws DeliveryException {
        Instant start = Instant.now();
        long t0 = System.nanoTime();

        String url = settings.getSlackWebhookUrl();
        if (url == null || !url.startsWith(CentralCspConstants.SLACK_WEBHOOK_PREFIX)) {
            throw new DeliveryException("slack_prefix_mismatch");
        }
        HttpUrl parsed;
        try {
            parsed = SsrfGuard.validate(url);
        } catch (SsrfGuard.SsrfBlockedException e) {
            throw new DeliveryException("url_blocked:" + e.getReason());
        }

        byte[] body;
        try {
            body = MAPPER.writeValueAsBytes(buildBlocks(payload));
        } catch (IOException e) {
            throw new DeliveryException("payload_serialization_failed");
        }

        Request req = new Request.Builder()
                .url(parsed)
                .header("Content-Type", "application/json; charset=utf-8")
                .header("User-Agent", "jahia-centralcsp/1.0")
                .post(RequestBody.create(body, JSON))
                .build();

        try (Response resp = client.newCall(req).execute()) {
            int code = resp.code();
            String snippet = safeBodySnippet(resp);
            if (code == 200 && "ok".equalsIgnoreCase(StringUtils.trim(snippet))) {
                return DeliveryResult.success(name(), start, (System.nanoTime() - t0) / 1_000_000L, code);
            }
            throw new DeliveryException("slack_http_" + code + ":" + snippet, code, null);
        } catch (IOException e) {
            throw new DeliveryException("network_error", 0, e);
        }
    }

    private Map<String, Object> buildBlocks(DigestPayload payload) {
        String banner = payload.isTest() ? "[TEST] " : "";
        Map<String, Object> root = new LinkedHashMap<>();
        List<Map<String, Object>> blocks = new ArrayList<>();

        Map<String, Object> header = new LinkedHashMap<>();
        header.put("type", "header");
        Map<String, Object> headerText = new LinkedHashMap<>();
        headerText.put("type", "plain_text");
        headerText.put("text", truncate(banner + "CentralCSP digest - "
                + nv(payload.getApplicationName()) + " (" + payload.getTotalCount() + " new)"));
        header.put("text", headerText);
        blocks.add(header);

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("type", "section");
        Map<String, Object> summaryText = new LinkedHashMap<>();
        summaryText.put("type", "mrkdwn");
        summaryText.put("text", truncate("*Site:* " + slackEscape(payload.getSiteName())
                + "\n*Window:* " + nv(toS(payload.getWindowFrom())) + " → " + nv(toS(payload.getWindowTo()))));
        summary.put("text", summaryText);
        if (payload.getLinkBackUrl() != null) {
            Map<String, Object> button = new LinkedHashMap<>();
            button.put("type", "button");
            Map<String, Object> btnText = new LinkedHashMap<>();
            btnText.put("type", "plain_text");
            btnText.put("text", "Open in Jahia");
            button.put("text", btnText);
            button.put("url", payload.getLinkBackUrl());
            summary.put("accessory", button);
        }
        blocks.add(summary);

        int max = Math.min(payload.getEscapedViolations().size(), CentralCspConstants.MAX_VIOLATIONS_IN_SLACK);
        for (int i = 0; i < max; i++) {
            CspViolation v = payload.getEscapedViolations().get(i);
            Map<String, Object> section = new LinkedHashMap<>();
            section.put("type", "section");
            Map<String, Object> text = new LinkedHashMap<>();
            text.put("type", "mrkdwn");
            text.put("text", truncate("*" + slackEscape(nv(v.directive)) + "* "
                    + slackEscape(nv(v.blockedURI)) + "\n_" + nv(v.createdAt) + "_"));
            section.put("text", text);
            blocks.add(section);
        }
        if (payload.getEscapedViolations().size() > max) {
            int more = payload.getEscapedViolations().size() - max;
            Map<String, Object> ctx = new LinkedHashMap<>();
            ctx.put("type", "context");
            Map<String, Object> ctxText = new LinkedHashMap<>();
            ctxText.put("type", "mrkdwn");
            ctxText.put("text", "+ " + more + " more - view all in Jahia");
            List<Map<String, Object>> elements = new ArrayList<>();
            elements.add(ctxText);
            ctx.put("elements", elements);
            blocks.add(ctx);
        }
        root.put("blocks", blocks);
        return root;
    }

    static String slackEscape(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static String truncate(String s) {
        if (s == null) return "";
        return s.length() > SLACK_TEXT_MAX ? s.substring(0, SLACK_TEXT_MAX) : s;
    }

    private static String nv(String s) { return s == null ? "" : s; }

    private static String toS(Instant i) { return i == null ? null : i.toString(); }

    /** SEC-012: size-capped read - never load more than MAX_RESPONSE_BYTES into memory. */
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
}
