package com.nexdiag.caplgen.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Deliberately a separate copy of the same shape defined in
 * did-parser-service, not a shared library. Each microservice owns its
 * own model of the data it consumes — this is the standard tradeoff of
 * microservice independence (services can evolve/deploy separately)
 * versus a shared model module (less duplication, but couples deploys).
 * For a project this size, independent copies keep each service
 * self-contained and easy to reason about on its own.
 */
public class DidEntry {
    private String did;
    private String name;
    private int dataLength;
    private List<String> readSessions = new ArrayList<>();
    private List<String> writeSessions = new ArrayList<>();
    private String securityLevel = "";
    private String serviceType = "22_2E";
    private String defaultValue = "";
    private String minValue = "";
    private String maxValue = "";
    private boolean eolDid = false;

    public String getDid() { return did; }
    public void setDid(String did) { this.did = did; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public int getDataLength() { return dataLength; }
    public void setDataLength(int dataLength) { this.dataLength = dataLength; }
    public List<String> getReadSessions() { return readSessions; }
    public void setReadSessions(List<String> readSessions) { this.readSessions = readSessions; }
    public List<String> getWriteSessions() { return writeSessions; }
    public void setWriteSessions(List<String> writeSessions) { this.writeSessions = writeSessions; }
    public String getSecurityLevel() { return securityLevel; }
    public void setSecurityLevel(String securityLevel) { this.securityLevel = securityLevel; }
    public String getServiceType() { return serviceType; }
    public void setServiceType(String serviceType) { this.serviceType = serviceType; }
    public String getDefaultValue() { return defaultValue; }
    public void setDefaultValue(String defaultValue) { this.defaultValue = defaultValue; }
    public String getMinValue() { return minValue; }
    public void setMinValue(String minValue) { this.minValue = minValue; }
    public String getMaxValue() { return maxValue; }
    public void setMaxValue(String maxValue) { this.maxValue = maxValue; }
    public boolean isEolDid() { return eolDid; }
    public void setEolDid(boolean eolDid) { this.eolDid = eolDid; }
}
