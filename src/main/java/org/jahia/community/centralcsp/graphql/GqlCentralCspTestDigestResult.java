package org.jahia.community.centralcsp.graphql;

import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;

import java.util.Collections;
import java.util.List;

@GraphQLName("GqlCentralCspTestDigestResult")
public class GqlCentralCspTestDigestResult {

    private final boolean success;
    private final List<GqlCentralCspChannelStatus> channelStatuses;

    public GqlCentralCspTestDigestResult(boolean success, List<GqlCentralCspChannelStatus> channelStatuses) {
        this.success = success;
        this.channelStatuses = channelStatuses == null ? Collections.emptyList() : channelStatuses;
    }

    @GraphQLField
    @GraphQLNonNull
    public Boolean getSuccess() { return success; }

    @GraphQLField
    @GraphQLNonNull
    public List<GqlCentralCspChannelStatus> getChannelStatuses() { return channelStatuses; }
}
