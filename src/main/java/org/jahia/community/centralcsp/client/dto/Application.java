package org.jahia.community.centralcsp.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public class Application {

    @JsonProperty("_id")
    public String id;

    public String name;
    public String url;

    public Application() { }

    public String getId() { return id; }
    public String getName() { return name; }
    public String getUrl() { return url; }
}
