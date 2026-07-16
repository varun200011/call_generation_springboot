package com.nexdiag.report.model;

import java.util.List;

public class ReportSummary {
    private String sourceFileName;
    private int total;
    private int passed;
    private int warning;
    private int failed;
    private double passRate;
    private List<TestResult> results;

    public ReportSummary(String sourceFileName, List<TestResult> results) {
        this.sourceFileName = sourceFileName;
        this.results = results;
        this.total = results.size();
        this.passed = (int) results.stream().filter(r -> "PASSED".equals(r.getStatus())).count();
        this.warning = (int) results.stream().filter(r -> "WARNING".equals(r.getStatus())).count();
        this.failed = (int) results.stream().filter(r -> "FAILED".equals(r.getStatus())).count();
        this.passRate = total == 0 ? 0.0 : Math.round((passed * 10000.0) / total) / 100.0;
    }

    public String getSourceFileName() { return sourceFileName; }
    public void setSourceFileName(String sourceFileName) { this.sourceFileName = sourceFileName; }
    public int getTotal() { return total; }
    public void setTotal(int total) { this.total = total; }
    public int getPassed() { return passed; }
    public void setPassed(int passed) { this.passed = passed; }
    public int getWarning() { return warning; }
    public void setWarning(int warning) { this.warning = warning; }
    public int getFailed() { return failed; }
    public void setFailed(int failed) { this.failed = failed; }
    public double getPassRate() { return passRate; }
    public void setPassRate(double passRate) { this.passRate = passRate; }
    public List<TestResult> getResults() { return results; }
    public void setResults(List<TestResult> results) { this.results = results; }
}
