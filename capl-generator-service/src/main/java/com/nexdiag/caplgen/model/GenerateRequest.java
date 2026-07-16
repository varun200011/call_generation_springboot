package com.nexdiag.caplgen.model;

import java.util.List;

public class GenerateRequest {
    private ProjectConfig config;
    private List<DidEntry> dids;

    public ProjectConfig getConfig() { return config; }
    public void setConfig(ProjectConfig config) { this.config = config; }
    public List<DidEntry> getDids() { return dids; }
    public void setDids(List<DidEntry> dids) { this.dids = dids; }
}
