package com.nexdiag.caplgen.model;

public class TestCase {
    private int id;
    private String type;       // session_switch, read_pos, read_neg, write_after_unlock, write_no_unlock, security_unlock
    private String name;       // human-readable description, e.g. "22 F1 99 in Default -> POS 62 TotalLen=7"
    private String request;    // hex bytes as a string, e.g. "03 22 F1 99 00 00 00 00"
    private String expected;   // e.g. "POS(62 F1 99)" or "NEG(7F 22 31)"
    private String did;        // which DID this belongs to (blank for pure preconditions)

    public TestCase() {}

    public TestCase(int id, String type, String name, String request, String expected, String did) {
        this.id = id; this.type = type; this.name = name;
        this.request = request; this.expected = expected; this.did = did;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getRequest() { return request; }
    public void setRequest(String request) { this.request = request; }
    public String getExpected() { return expected; }
    public void setExpected(String expected) { this.expected = expected; }
    public String getDid() { return did; }
    public void setDid(String did) { this.did = did; }
}
