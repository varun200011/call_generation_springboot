package com.nexdiag.caplgen.model;

import java.util.List;
import java.util.Map;

public class GenerateResult {
    private List<TestCase> testCases;
    private String caplSource;
    private Map<String, Integer> breakdown; // type -> count, mirrors the full-breakdown feature from the browser tool
    private int totalTestCases;

    public GenerateResult(List<TestCase> testCases, String caplSource, Map<String, Integer> breakdown) {
        this.testCases = testCases;
        this.caplSource = caplSource;
        this.breakdown = breakdown;
        this.totalTestCases = testCases.size();
    }

    public List<TestCase> getTestCases() { return testCases; }
    public void setTestCases(List<TestCase> testCases) { this.testCases = testCases; }
    public String getCaplSource() { return caplSource; }
    public void setCaplSource(String caplSource) { this.caplSource = caplSource; }
    public Map<String, Integer> getBreakdown() { return breakdown; }
    public void setBreakdown(Map<String, Integer> breakdown) { this.breakdown = breakdown; }
    public int getTotalTestCases() { return totalTestCases; }
    public void setTotalTestCases(int totalTestCases) { this.totalTestCases = totalTestCases; }
}
