package org.jahia.community.centralcsp.graphql;

import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;
import org.jahia.community.centralcsp.client.dto.CspViolation;

@GraphQLName("GqlCentralCspViolation")
public class GqlCentralCspViolation {

    private final CspViolation v;

    public GqlCentralCspViolation(CspViolation v) {
        this.v = v;
    }

    @GraphQLField
    @GraphQLNonNull
    public String getId() { return v.id == null ? "" : v.id; }

    @GraphQLField public String getApplication() { return v.application; }
    @GraphQLField public String getPolicy() { return v.policy; }
    @GraphQLField public String getDocumentURI() { return v.documentURI; }
    @GraphQLField public String getDocumentOrigin() { return v.documentOrigin; }
    @GraphQLField public String getBlockedURI() { return v.blockedURI; }
    @GraphQLField public String getBlockedOrigin() { return v.blockedOrigin; }
    @GraphQLField public String getDirective() { return v.directive; }
    @GraphQLField public String getDisposition() { return v.disposition; }
    @GraphQLField public Integer getStatusCode() { return v.statusCode; }
    @GraphQLField public String getBrowserName() { return v.browserName; }
    @GraphQLField public String getBrowserVersion() { return v.browserVersion; }
    @GraphQLField public String getBrowserPlatform() { return v.browserPlatform; }

    @GraphQLField
    @GraphQLNonNull
    public String getCreatedAt() { return v.createdAt == null ? "" : v.createdAt; }
}
