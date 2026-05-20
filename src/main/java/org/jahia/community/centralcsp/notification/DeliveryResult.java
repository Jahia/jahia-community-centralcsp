package org.jahia.community.centralcsp.notification;

import java.time.Instant;

/** Result of one channel's attempt to deliver a digest. */
public final class DeliveryResult {

    private final String channelName;
    private final boolean success;
    private final Instant attemptedAt;
    private final long durationMs;
    private final int statusCode;
    private final String redactedError;

    public DeliveryResult(String channelName, boolean success, Instant attemptedAt, long durationMs,
                          int statusCode, String redactedError) {
        this.channelName = channelName;
        this.success = success;
        this.attemptedAt = attemptedAt;
        this.durationMs = durationMs;
        this.statusCode = statusCode;
        this.redactedError = redactedError;
    }

    public String getChannelName() { return channelName; }
    public boolean isSuccess() { return success; }
    public Instant getAttemptedAt() { return attemptedAt; }
    public long getDurationMs() { return durationMs; }
    public int getStatusCode() { return statusCode; }
    public String getRedactedError() { return redactedError; }

    public static DeliveryResult success(String name, Instant at, long dur, int status) {
        return new DeliveryResult(name, true, at, dur, status, null);
    }

    public static DeliveryResult failure(String name, Instant at, long dur, int status, String redacted) {
        return new DeliveryResult(name, false, at, dur, status, redacted);
    }
}
