package org.jahia.community.centralcsp.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;

@GraphQLName("GqlCentralCspWorkspace")
public class GqlCentralCspWorkspace {
    private final String id;
    private final String name;

    public GqlCentralCspWorkspace(String id, String name) {
        this.id = id;
        this.name = name;
    }

    @GraphQLField
    @GraphQLNonNull
    @GraphQLDescription("Workspace identifier")
    public String getId() { return id; }

    @GraphQLField
    @GraphQLNonNull
    public String getName() { return name == null ? "" : name; }
}
