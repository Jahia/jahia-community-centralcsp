package org.jahia.community.centralcsp.graphql;

import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;

import java.util.Collections;
import java.util.List;

@GraphQLName("GqlCentralCspTestDigestResult")
public class GqlCentralCspTestDigestResult {

    private final boolean triggered;
    private final List<GqlCentralCspChannelStatus> perChannel;

    public GqlCentralCspTestDigestResult(boolean triggered, List<GqlCentralCspChannelStatus> perChannel) {
        this.triggered = triggered;
        this.perChannel = perChannel == null ? Collections.emptyList() : perChannel;
    }

    @GraphQLField
    @GraphQLNonNull
    public Boolean getTriggered() { return triggered; }

    @GraphQLField
    @GraphQLNonNull
    public List<GqlCentralCspChannelStatus> getPerChannel() { return perChannel; }
}
