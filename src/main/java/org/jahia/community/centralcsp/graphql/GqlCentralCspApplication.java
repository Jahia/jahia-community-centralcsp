package org.jahia.community.centralcsp.graphql;

import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;

@GraphQLName("GqlCentralCspApplication")
public class GqlCentralCspApplication {
    private final String id;
    private final String name;
    private final String url;

    public GqlCentralCspApplication(String id, String name, String url) {
        this.id = id;
        this.name = name;
        this.url = url;
    }

    @GraphQLField
    @GraphQLNonNull
    public String getId() { return id; }

    @GraphQLField
    @GraphQLNonNull
    public String getName() { return name == null ? "" : name; }

    @GraphQLField
    public String getUrl() { return url; }
}
