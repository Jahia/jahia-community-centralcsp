package org.jahia.community.centralcsp.client;

/** Thrown when CentralCSP cannot be reached (network error, 5xx, timeout). */
public class CentralCspUnreachableException extends CentralCspException {
    public CentralCspUnreachableException(Kind kind, int status, String message, Throwable cause) {
        super(kind, status, message, cause);
    }
}
