package org.jahia.community.centralcsp.notification.channel;

import org.apache.commons.lang3.StringUtils;
import org.jahia.community.centralcsp.CentralCspConstants;
import org.jahia.community.centralcsp.client.dto.CspViolation;
import org.jahia.community.centralcsp.notification.DeliveryException;
import org.jahia.community.centralcsp.notification.DeliveryResult;
import org.jahia.community.centralcsp.notification.DigestPayload;
import org.jahia.community.centralcsp.notification.NotificationChannel;
import org.jahia.community.centralcsp.service.CentralCspSettingsService;
import org.jahia.community.centralcsp.service.model.SiteSettings;
import org.jahia.services.mail.MailService;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Email digest delivery via Jahia's MailService. */
@Component(service = NotificationChannel.class, immediate = true)
public class EmailChannel implements NotificationChannel {

    private static final Logger LOGGER = LoggerFactory.getLogger(EmailChannel.class);

    // RFC 5322 simplified: anti-injection (CR/LF) + a permissive but realistic shape.
    private static final Pattern EMAIL = Pattern.compile(
            "^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$");

    private CentralCspSettingsService settingsService;

    @Reference
    void setSettingsService(CentralCspSettingsService s) {
        this.settingsService = s;
    }

    @Override
    public String name() {
        return CentralCspConstants.CHANNEL_EMAIL;
    }

    @Override
    public boolean isEnabled(SiteSettings settings) {
        // Email is enabled whenever we can compute at least one recipient (configured or fallback).
        if (settings.getDigestRecipients() != null && !settings.getDigestRecipients().isEmpty()) {
            return true;
        }
        String fallback = settingsService == null ? null : settingsService.resolveDefaultRecipient(settings.getSiteKey());
        return StringUtils.isNotBlank(fallback);
    }

    @Override
    public DeliveryResult deliver(DigestPayload payload, SiteSettings settings) throws DeliveryException {
        Instant start = Instant.now();
        long t0 = System.nanoTime();
        MailService mailService;
        try {
            mailService = MailService.getInstance();
        } catch (RuntimeException e) {
            throw new DeliveryException("mail_service_unavailable");
        }
        if (!mailService.isEnabled()) {
            throw new DeliveryException("mail_service_disabled");
        }

        List<String> recipients = resolveRecipients(settings);
        if (recipients.isEmpty()) {
            throw new DeliveryException("no_recipient");
        }

        String sender = mailService.defaultSender();
        String testBanner = payload.isTest() ? "[TEST] " : "";
        String subject = DigestPayload.stripControl(String.format(
                "%sCentralCSP digest - %s - %d new violation(s)",
                testBanner,
                payload.getApplicationName() == null ? "" : payload.getApplicationName(),
                payload.getTotalCount()));

        String htmlBody = renderTemplate("/email-templates/digest.html.template", payload, true, testBanner);
        String textBody = renderTemplate("/email-templates/digest.text.template", payload, false, testBanner);

        // SEC-002: Per SPEC §9.7, never concatenate recipients into a single string;
        // send one message per recipient to eliminate any header-injection vector.
        Exception lastFailure = null;
        int sent = 0;
        for (String to : recipients) {
            try {
                mailService.sendMessage(sender, to, null, null, subject, textBody, htmlBody);
                sent++;
            } catch (Exception e) {
                lastFailure = e;
                LOGGER.warn("Email delivery failed for site {}: {}", settings.getSiteKey(), e.getClass().getSimpleName());
            }
        }
        if (sent == 0 && lastFailure != null) {
            throw new DeliveryException("email_send_failed");
        }
        return DeliveryResult.success(name(), start, (System.nanoTime() - t0) / 1_000_000L, 0);
    }

    private List<String> resolveRecipients(SiteSettings settings) {
        List<String> out = new ArrayList<>();
        if (settings.getDigestRecipients() != null) {
            for (String r : settings.getDigestRecipients()) {
                String trimmed = StringUtils.trimToNull(r);
                if (trimmed != null && isValidEmail(trimmed)) {
                    out.add(trimmed);
                }
            }
        }
        if (out.isEmpty() && settingsService != null) {
            String fallback = settingsService.resolveDefaultRecipient(settings.getSiteKey());
            if (StringUtils.isNotBlank(fallback) && isValidEmail(fallback)) {
                out.add(fallback);
            }
        }
        return out;
    }

    public static boolean isValidEmail(String s) {
        if (s == null) return false;
        if (s.indexOf('\r') >= 0 || s.indexOf('\n') >= 0) return false;
        return EMAIL.matcher(s).matches();
    }

    private String renderTemplate(String resource, DigestPayload payload, boolean html, String banner) throws DeliveryException {
        String tpl;
        try (InputStream in = getClass().getResourceAsStream(resource)) {
            if (in == null) {
                throw new DeliveryException("template_missing");
            }
            tpl = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new DeliveryException("template_read_failed");
        }
        return tpl
                .replace("{testBanner}", banner)
                .replace("{siteName}", nv(payload.getSiteName()))
                .replace("{applicationName}", nv(payload.getApplicationName()))
                .replace("{windowFrom}", nv(payload.getWindowFrom() == null ? "" : payload.getWindowFrom().toString()))
                .replace("{windowTo}", nv(payload.getWindowTo() == null ? "" : payload.getWindowTo().toString()))
                .replace("{count}", Integer.toString(payload.getTotalCount()))
                .replace("{rowsHtml}", html ? renderRowsHtml(payload) : "")
                .replace("{rowsText}", html ? "" : renderRowsText(payload))
                .replace("{linkUrl}", nv(payload.getLinkBackUrl()));
    }

    private String renderRowsHtml(DigestPayload payload) {
        StringBuilder sb = new StringBuilder();
        int max = Math.min(payload.getEscapedViolations().size(), CentralCspConstants.MAX_VIOLATIONS_IN_EMAIL_BODY);
        for (int i = 0; i < max; i++) {
            CspViolation v = payload.getEscapedViolations().get(i);
            sb.append("<tr>")
                    .append("<td>").append(nv(v.createdAt)).append("</td>")
                    .append("<td>").append(nv(v.directive)).append("</td>")
                    .append("<td>").append(nv(v.blockedURI)).append("</td>")
                    .append("<td>").append(nv(v.documentURI)).append("</td>")
                    .append("<td>").append(nv(v.browserName)).append(' ').append(nv(v.browserVersion)).append("</td>")
                    .append("</tr>");
        }
        if (payload.getEscapedViolations().size() > max) {
            int more = payload.getEscapedViolations().size() - max;
            sb.append("<tr><td colspan=\"5\"><em>+ ").append(more)
                    .append(" more - see UI for full list</em></td></tr>");
        }
        return sb.toString();
    }

    private String renderRowsText(DigestPayload payload) {
        StringBuilder sb = new StringBuilder();
        int max = Math.min(payload.getEscapedViolations().size(), CentralCspConstants.MAX_VIOLATIONS_IN_EMAIL_BODY);
        for (int i = 0; i < max; i++) {
            CspViolation v = payload.getEscapedViolations().get(i);
            sb.append("- ").append(nv(v.createdAt))
                    .append(" | ").append(nv(v.directive))
                    .append(" | ").append(nv(v.blockedURI))
                    .append('\n');
        }
        if (payload.getEscapedViolations().size() > max) {
            sb.append("(+ ").append(payload.getEscapedViolations().size() - max).append(" more)\n");
        }
        return sb.toString();
    }

    private static String nv(String s) {
        return s == null ? "" : s;
    }
}
