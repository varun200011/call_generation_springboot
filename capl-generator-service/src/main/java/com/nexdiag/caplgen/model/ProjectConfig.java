package com.nexdiag.caplgen.model;

public class ProjectConfig {
    private String projectName = "Project";
    private String canChannel = "CAN1";
    private String txId = "0x7E0";
    private String rxId = "0x7E8";
    private String sessDefault = "0x01";
    private String sessProgramming = "0x02";
    private String sessExtended = "0x03";
    private String securityFormula = "(seed + 0x17061981) ^ (seed + 0x30101978)";

    public String getProjectName() { return projectName; }
    public void setProjectName(String projectName) { this.projectName = projectName; }
    public String getCanChannel() { return canChannel; }
    public void setCanChannel(String canChannel) { this.canChannel = canChannel; }
    public String getTxId() { return txId; }
    public void setTxId(String txId) { this.txId = txId; }
    public String getRxId() { return rxId; }
    public void setRxId(String rxId) { this.rxId = rxId; }
    public String getSessDefault() { return sessDefault; }
    public void setSessDefault(String sessDefault) { this.sessDefault = sessDefault; }
    public String getSessProgramming() { return sessProgramming; }
    public void setSessProgramming(String sessProgramming) { this.sessProgramming = sessProgramming; }
    public String getSessExtended() { return sessExtended; }
    public void setSessExtended(String sessExtended) { this.sessExtended = sessExtended; }
    public String getSecurityFormula() { return securityFormula; }
    public void setSecurityFormula(String securityFormula) { this.securityFormula = securityFormula; }
}
