package org.jahia.community.centralcsp.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public class Workspace {

    @JsonProperty("_id")
    public String id;

    public String name;

    public Workspace() { }

    public String getId() { return id; }
    public String getName() { return name; }
}
