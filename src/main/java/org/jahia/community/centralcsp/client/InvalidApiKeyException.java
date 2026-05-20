package org.jahia.community.centralcsp.client;

/** Thrown when CentralCSP returns 401/403 in response to a request. */
public class InvalidApiKeyException extends CentralCspException {
    public InvalidApiKeyException(int status) {
        super(Kind.UNAUTHORIZED, status, "CentralCSP rejected the API key");
    }
}
