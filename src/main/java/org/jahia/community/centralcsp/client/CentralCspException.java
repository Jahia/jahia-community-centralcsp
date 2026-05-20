package org.jahia.community.centralcsp.client;

/** Base checked exception for CentralCSP client errors. */
public class CentralCspException extends Exception {

    public enum Kind { UNAUTHORIZED, NOT_FOUND, RATE_LIMITED, SERVER_ERROR, NETWORK, MALFORMED_RESPONSE, INVALID_URL }

    private final Kind kind;
    private final int httpStatus;

    public CentralCspException(Kind kind, String message) {
        this(kind, 0, message, null);
    }

    public CentralCspException(Kind kind, int httpStatus, String message) {
        this(kind, httpStatus, message, null);
    }

    public CentralCspException(Kind kind, int httpStatus, String message, Throwable cause) {
        super(message, cause);
        this.kind = kind;
        this.httpStatus = httpStatus;
    }

    public Kind getKind() { return kind; }

    public int getHttpStatus() { return httpStatus; }
}
