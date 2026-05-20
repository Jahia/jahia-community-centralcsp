package org.jahia.community.centralcsp.notification;

/**
 * Thrown by a channel when delivery fails. The {@link #getMessage()} is pre-redacted
 * (no secrets, no full URLs) and safe to surface to the UI.
 */
public class DeliveryException extends Exception {

    private final int httpStatus;

    public DeliveryException(String redactedMessage) {
        this(redactedMessage, 0, null);
    }

    public DeliveryException(String redactedMessage, int httpStatus, Throwable cause) {
        super(redactedMessage, cause);
        this.httpStatus = httpStatus;
    }

    public int getHttpStatus() { return httpStatus; }
}
