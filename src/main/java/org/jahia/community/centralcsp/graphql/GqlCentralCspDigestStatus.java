package org.jahia.community.centralcsp.graphql;

import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;

@GraphQLName("GqlCentralCspDigestStatus")
public class GqlCentralCspDigestStatus {

    private final String lastDigestRunAt;
    private final String lastDigestStatus;
    private final String lastDigestError;
    private final String lastCursor;
    private final String nextFireTime;

    public GqlCentralCspDigestStatus(String lastDigestRunAt, String lastDigestStatus, String lastDigestError,
                                     String lastCursor, String nextFireTime) {
        this.lastDigestRunAt = lastDigestRunAt;
        this.lastDigestStatus = lastDigestStatus;
        this.lastDigestError = lastDigestError;
        this.lastCursor = lastCursor;
        this.nextFireTime = nextFireTime;
    }

    @GraphQLField public String getLastDigestRunAt() { return lastDigestRunAt; }
    @GraphQLField public String getLastDigestStatus() { return lastDigestStatus; }
    @GraphQLField public String getLastDigestError() { return lastDigestError; }
    @GraphQLField public String getLastCursor() { return lastCursor; }
    @GraphQLField public String getNextFireTime() { return nextFireTime; }
}
