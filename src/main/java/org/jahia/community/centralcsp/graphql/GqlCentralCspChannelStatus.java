package org.jahia.community.centralcsp.graphql;

import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;

@GraphQLName("GqlCentralCspChannelStatus")
public class GqlCentralCspChannelStatus {

    private final String name;
    private final boolean enabled;
    private final String lastDeliveryAt;
    private final String lastStatus;
    private final String lastError;

    public GqlCentralCspChannelStatus(String name, boolean enabled, String lastDeliveryAt, String lastStatus, String lastError) {
        this.name = name;
        this.enabled = enabled;
        this.lastDeliveryAt = lastDeliveryAt;
        this.lastStatus = lastStatus;
        this.lastError = lastError;
    }

    @GraphQLField
    @GraphQLNonNull
    public String getName() { return name; }

    @GraphQLField
    @GraphQLNonNull
    public Boolean getEnabled() { return enabled; }

    @GraphQLField
    public String getLastDeliveryAt() { return lastDeliveryAt; }

    @GraphQLField
    public String getLastStatus() { return lastStatus; }

    @GraphQLField
    public String getLastError() { return lastError; }

    public static GqlCentralCspChannelStatus parse(String serialized, boolean enabled) {
        // format: "<name>|<lastDeliveryAtISO>|<lastStatus>|<truncatedError>"
        if (serialized == null) {
            return new GqlCentralCspChannelStatus("", enabled, null, null, null);
        }
        String[] p = serialized.split("\\|", -1);
        String n = p.length > 0 ? p[0] : "";
        String at = p.length > 1 && !p[1].isEmpty() ? p[1] : null;
        String st = p.length > 2 && !p[2].isEmpty() ? p[2] : null;
        String err = p.length > 3 && !p[3].isEmpty() ? p[3] : null;
        return new GqlCentralCspChannelStatus(n, enabled, at, st, err);
    }
}
