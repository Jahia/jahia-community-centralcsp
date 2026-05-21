package org.jahia.community.centralcsp.notification;

import org.jahia.community.centralcsp.CentralCspConstants;
import org.jahia.community.centralcsp.service.model.SiteSettings;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.component.annotations.ReferenceCardinality;
import org.osgi.service.component.annotations.ReferencePolicy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * Fans a single {@link DigestPayload} out to every enabled {@link NotificationChannel}.
 * Aggregates {@link DeliveryResult}s into a {@link DigestRunOutcome} for the digest job
 * to persist via the settings service.
 */
@Component(service = NotificationDispatcher.class, immediate = true)
public class NotificationDispatcher {

    private static final Logger LOGGER = LoggerFactory.getLogger(NotificationDispatcher.class);

    private final List<NotificationChannel> channels = new CopyOnWriteArrayList<>();

    @Reference(cardinality = ReferenceCardinality.MULTIPLE, policy = ReferencePolicy.DYNAMIC,
            service = NotificationChannel.class, bind = "bindChannel", unbind = "unbindChannel")
    void bindChannel(NotificationChannel ch) {
        channels.add(ch);
    }

    void unbindChannel(NotificationChannel ch) {
        channels.remove(ch);
    }

    public DigestRunOutcome dispatch(DigestPayload payload, SiteSettings settings,
                                     Collection<String> targetChannelNames) {
        Set<String> targets = targetChannelNames == null || targetChannelNames.isEmpty()
                ? null : new LinkedHashSet<>(targetChannelNames);

        List<NotificationChannel> active = new ArrayList<>();
        for (NotificationChannel c : channels) {
            if (targets != null && !targets.contains(c.name())) {
                continue;
            }
            if (c.isEnabled(settings)) {
                active.add(c);
            }
        }
        if (active.isEmpty()) {
            return new DigestRunOutcome(true, false, Collections.emptyList());
        }
        ExecutorService exec = Executors.newFixedThreadPool(Math.min(active.size(), 3));
        Map<NotificationChannel, Future<DeliveryResult>> futures = new HashMap<>();
        try {
            for (NotificationChannel c : active) {
                futures.put(c, exec.submit(() -> attempt(c, payload, settings)));
            }
            List<DeliveryResult> out = new ArrayList<>(active.size());
            for (Map.Entry<NotificationChannel, Future<DeliveryResult>> e : futures.entrySet()) {
                try {
                    out.add(e.getValue().get(60, TimeUnit.SECONDS));
                } catch (Exception ex) {
                    LOGGER.warn("Channel {} delivery aborted: {}", e.getKey().name(), ex.getClass().getSimpleName());
                    out.add(DeliveryResult.failure(e.getKey().name(), Instant.now(), 0, 0, "aborted"));
                }
            }
            boolean anyOk = out.stream().anyMatch(DeliveryResult::isSuccess);
            boolean allOk = out.stream().allMatch(DeliveryResult::isSuccess);
            return new DigestRunOutcome(allOk, anyOk, out);
        } finally {
            exec.shutdownNow();
        }
    }

    private DeliveryResult attempt(NotificationChannel c, DigestPayload payload, SiteSettings settings) {
        Instant start = Instant.now();
        long t0 = System.nanoTime();
        try {
            return c.deliver(payload, settings);
        } catch (DeliveryException e) {
            return DeliveryResult.failure(c.name(), start,
                    (System.nanoTime() - t0) / 1_000_000L, e.getHttpStatus(),
                    redacted(e.getMessage()));
        } catch (RuntimeException e) {
            // SEC-016: do not log the full stack trace at WARN - OkHttp/network exception
            // messages can carry the configured webhook hostname, leaking it into server logs.
            LOGGER.warn("Channel {} unexpected failure: {}", c.name(), e.getClass().getSimpleName());
            LOGGER.debug("Channel {} unexpected failure (details)", c.name(), e);
            return DeliveryResult.failure(c.name(), start,
                    (System.nanoTime() - t0) / 1_000_000L, 0,
                    "internal_error");
        }
    }

    private static String redacted(String msg) {
        if (msg == null) return "error";
        return msg.length() > CentralCspConstants.MAX_ERROR_MSG_LENGTH
                ? msg.substring(0, CentralCspConstants.MAX_ERROR_MSG_LENGTH) : msg;
    }

    /** Serializes a delivery result into the pipe-separated channelStatuses[] storage form. */
    public static String serializeStatus(DeliveryResult r) {
        StringBuilder sb = new StringBuilder();
        sb.append(safe(r.getChannelName())).append('|')
                .append(r.getAttemptedAt() == null ? "" : DateTimeFormatter.ISO_INSTANT.format(r.getAttemptedAt())).append('|')
                .append(r.isSuccess() ? "success" : "failure").append('|')
                .append(safe(r.getRedactedError()));
        return sb.toString();
    }

    private static String safe(String s) {
        return s == null ? "" : s.replace('|', '/').replace('\n', ' ').replace('\r', ' ');
    }

    public static final class DigestRunOutcome {
        private final boolean allSucceeded;
        private final boolean anySucceeded;
        private final List<DeliveryResult> perChannel;

        public DigestRunOutcome(boolean allSucceeded, boolean anySucceeded, List<DeliveryResult> perChannel) {
            this.allSucceeded = allSucceeded;
            this.anySucceeded = anySucceeded;
            this.perChannel = perChannel;
        }
        public boolean isAllSucceeded() { return allSucceeded; }
        public boolean isAnySucceeded() { return anySucceeded; }
        public List<DeliveryResult> getPerChannel() { return perChannel; }
    }
}
