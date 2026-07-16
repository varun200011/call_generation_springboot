package com.nexdiag.report.model;

public class TestResult {
    private int index;
    private String category = "General";
    private String name;
    private String request;
    private String expected;
    private String response;
    private String status; // PASSED, WARNING, FAILED, UNKNOWN
    private String rawResult;

    public int getIndex() { return index; }
    public void setIndex(int index) { this.index = index; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getRequest() { return request; }
    public void setRequest(String request) { this.request = request; }
    public String getExpected() { return expected; }
    public void setExpected(String expected) { this.expected = expected; }
    public String getResponse() { return response; }
    public void setResponse(String response) { this.response = response; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getRawResult() { return rawResult; }
    public void setRawResult(String rawResult) { this.rawResult = rawResult; }
}
