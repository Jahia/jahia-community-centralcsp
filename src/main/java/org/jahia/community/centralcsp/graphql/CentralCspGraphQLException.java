package org.jahia.community.centralcsp.graphql;

import graphql.ErrorClassification;
import graphql.ErrorType;
import graphql.GraphQLError;
import graphql.language.SourceLocation;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Typed GraphQL error carrying an extension {@code code} (and optional {@code channel}). */
public class CentralCspGraphQLException extends RuntimeException implements GraphQLError {

    private final String code;
    private final String channel;

    public CentralCspGraphQLException(String code, String message) {
        this(code, null, message);
    }

    public CentralCspGraphQLException(String code, String channel, String message) {
        super(message);
        this.code = code;
        this.channel = channel;
    }

    @Override
    public List<SourceLocation> getLocations() {
        return Collections.emptyList();
    }

    @Override
    public ErrorClassification getErrorType() {
        return ErrorType.ValidationError;
    }

    @Override
    public Map<String, Object> getExtensions() {
        Map<String, Object> ext = new LinkedHashMap<>();
        ext.put("code", code);
        if (channel != null) {
            ext.put("channel", channel);
        }
        return ext;
    }
}
