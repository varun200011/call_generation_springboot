package com.nexdiag.didparser.model;

import java.util.List;
import java.util.Map;

/**
 * Response envelope for a parse operation — the DIDs found, plus metadata
 * about what happened during parsing, so a caller (or a frontend) can show
 * a meaningful summary instead of just a raw array.
 */
public class ParseResult {

    private String sourceFileName;
    private String sourceType;          // "excel" or "cdd"
    private int totalDidsFound;
    private int didsWithResolvedLength;
    private Map<String, String> columnMapping; // which source column fed which field (Excel only)
    private List<DidEntry> dids;
    private List<String> warnings;

    public ParseResult() {}

    public ParseResult(String sourceFileName, String sourceType, List<DidEntry> dids,
                        Map<String, String> columnMapping, List<String> warnings) {
        this.sourceFileName = sourceFileName;
        this.sourceType = sourceType;
        this.dids = dids;
        this.totalDidsFound = dids.size();
        this.didsWithResolvedLength = (int) dids.stream().filter(d -> d.getDataLength() > 0).count();
        this.columnMapping = columnMapping;
        this.warnings = warnings;
    }

    public String getSourceFileName() { return sourceFileName; }
    public void setSourceFileName(String sourceFileName) { this.sourceFileName = sourceFileName; }

    public String getSourceType() { return sourceType; }
    public void setSourceType(String sourceType) { this.sourceType = sourceType; }

    public int getTotalDidsFound() { return totalDidsFound; }
    public void setTotalDidsFound(int totalDidsFound) { this.totalDidsFound = totalDidsFound; }

    public int getDidsWithResolvedLength() { return didsWithResolvedLength; }
    public void setDidsWithResolvedLength(int didsWithResolvedLength) { this.didsWithResolvedLength = didsWithResolvedLength; }

    public Map<String, String> getColumnMapping() { return columnMapping; }
    public void setColumnMapping(Map<String, String> columnMapping) { this.columnMapping = columnMapping; }

    public List<DidEntry> getDids() { return dids; }
    public void setDids(List<DidEntry> dids) { this.dids = dids; }

    public List<String> getWarnings() { return warnings; }
    public void setWarnings(List<String> warnings) { this.warnings = warnings; }
}
