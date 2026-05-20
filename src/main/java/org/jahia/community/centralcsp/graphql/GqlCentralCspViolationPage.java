package org.jahia.community.centralcsp.graphql;

import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;

import java.util.List;

@GraphQLName("GqlCentralCspViolationPage")
public class GqlCentralCspViolationPage {

    private final List<GqlCentralCspViolation> data;
    private final String nextCursor;
    private final int limit;

    public GqlCentralCspViolationPage(List<GqlCentralCspViolation> data, String nextCursor, int limit) {
        this.data = data;
        this.nextCursor = nextCursor;
        this.limit = limit;
    }

    @GraphQLField
    @GraphQLNonNull
    public List<GqlCentralCspViolation> getData() { return data; }

    @GraphQLField
    public String getNextCursor() { return nextCursor; }

    @GraphQLField
    @GraphQLNonNull
    public Integer getLimit() { return limit; }
}
