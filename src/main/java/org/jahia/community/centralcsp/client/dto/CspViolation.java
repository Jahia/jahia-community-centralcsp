package org.jahia.community.centralcsp.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public class CspViolation {

    @JsonProperty("_id")
    public String id;

    public String application;
    public String policy;
    public String documentURI;
    public String documentOrigin;
    public String blockedURI;
    public String blockedOrigin;
    public String directive;
    public String disposition;
    public Integer statusCode;
    public String browserName;
    public String browserVersion;
    public String browserPlatform;
    public String createdAt;

    public CspViolation() { }

    public String getId() { return id; }
    public String getApplication() { return application; }
    public String getPolicy() { return policy; }
    public String getDocumentURI() { return documentURI; }
    public String getDocumentOrigin() { return documentOrigin; }
    public String getBlockedURI() { return blockedURI; }
    public String getBlockedOrigin() { return blockedOrigin; }
    public String getDirective() { return directive; }
    public String getDisposition() { return disposition; }
    public Integer getStatusCode() { return statusCode; }
    public String getBrowserName() { return browserName; }
    public String getBrowserVersion() { return browserVersion; }
    public String getBrowserPlatform() { return browserPlatform; }
    public String getCreatedAt() { return createdAt; }
}
