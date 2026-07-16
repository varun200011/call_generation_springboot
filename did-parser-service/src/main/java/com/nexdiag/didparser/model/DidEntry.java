package com.nexdiag.didparser.model;

import java.util.ArrayList;
import java.util.List;

/**
 * One row of the DID table. Field names deliberately mirror the shape the
 * original browser-based generator used internally (cfg.dids entries),
 * so downstream services / a future frontend can consume this without
 * any conceptual translation.
 */
public class DidEntry {

    private String did;                 // e.g. "0xF199"
    private String name;                // e.g. "PROGRAMMING_DATE_DID"
    private int dataLength;             // byte length of the data portion
    private List<String> readSessions = new ArrayList<>();   // e.g. ["0x01","0x02","0x03"]
    private List<String> writeSessions = new ArrayList<>();  // e.g. ["0x02","0x03"]
    private String securityLevel = "";  // "level1", "level_eol", or "" for none
    private String serviceType = "22_2E"; // "22" (read-only), "22_2E", "2F" (IO control), "31" (routine control)
    private String defaultValue = "";
    private String minValue = "";
    private String maxValue = "";
    private boolean eolDid = false;

    public DidEntry() {}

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
