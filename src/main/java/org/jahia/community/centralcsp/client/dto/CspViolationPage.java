package org.jahia.community.centralcsp.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.Collections;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public class CspViolationPage {

    public List<CspViolation> data;
    public String nextCursor;
    public Integer limit;

    public CspViolationPage() { }

    public List<CspViolation> getData() {
        return data == null ? Collections.emptyList() : data;
    }

    public String getNextCursor() { return nextCursor; }

    public int getLimit() { return limit == null ? 0 : limit; }
}
