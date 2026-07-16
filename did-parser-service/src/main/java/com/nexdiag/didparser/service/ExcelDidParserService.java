package com.nexdiag.didparser.service;

import com.nexdiag.didparser.model.DidEntry;
import com.nexdiag.didparser.model.ParseResult;
import org.apache.poi.ss.usermodel.*;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses an SRD Excel sheet into a DID list.
 *
 * This is a direct port of logic originally built and debugged in the
 * browser-based tool's JavaScript, carrying forward two specific fixes
 * that were found the hard way against real production spreadsheets:
 *
 *  1. Column auto-detection is FIRST-MATCH-WINS, not last-match-wins.
 *     A naive "loop every header, check if it contains the keyword" will
 *     pick whichever matching header appears LAST in the sheet if you
 *     keep overwriting the selection on every match. That is wrong: a
 *     real SRD had both "Write($2E)" and "Write Support" columns, both
 *     containing the word "write", and a last-match-wins scan silently
 *     picked the wrong one.
 *
 *  2. DID hex normalization must NOT reinterpret bare digits as decimal.
 *     Some SRDs write the DID as bare digits without a "0x" prefix
 *     (e.g. "4640" meaning DID 0x4640). A tempting "fallback" is: if it
 *     doesn't start with 0x, parse it as a plain number and convert to
 *     hex — but that is wrong. parseInt("4640") followed by toString(16)
 *     computes the hex representation of the DECIMAL number 4640, which
 *     is 0x1220 — not 0x4640. The digits were always meant to be read as
 *     hex characters directly; only the "0x" prefix was missing.
 */
@Service
public class ExcelDidParserService {

    private static final Map<String, List<String>> COLUMN_KEYWORDS = new LinkedHashMap<>();
    static {
        COLUMN_KEYWORDS.put("did", List.of("did", "id", "identifier", "hex"));
        COLUMN_KEYWORDS.put("name", List.of("name", "desc", "signal"));
        COLUMN_KEYWORDS.put("length", List.of("length", "len", "size", "bytes"));
        COLUMN_KEYWORDS.put("read", List.of("read", "readable"));
        COLUMN_KEYWORDS.put("write", List.of("write", "writable"));
        COLUMN_KEYWORDS.put("security", List.of("security", "sec", "level"));
        COLUMN_KEYWORDS.put("default", List.of("default", "value", "def"));
        COLUMN_KEYWORDS.put("range", List.of("range", "min", "max"));
        COLUMN_KEYWORDS.put("ioControl", List.of("i/o", "io control", "iocontrol", "ioctrl"));
    }

    private static final Pattern HEX_TOKEN = Pattern.compile("^0x[0-9a-fA-F]{1,2}$|^[0-9a-fA-F]{1,2}$");
    private static final Pattern IO_CONTROL_PHRASE = Pattern.compile(
            "\\bi\\s*/?\\s*o\\s*control\\b|\\bioctrl\\b|\\bio\\s*control\\b", Pattern.CASE_INSENSITIVE);

    public ParseResult parse(MultipartFile file) throws IOException {
        List<String> warnings = new ArrayList<>();

        try (InputStream is = file.getInputStream();
             Workbook wb = WorkbookFactory.create(is)) {

            Sheet sheet = wb.getSheetAt(0);
            int headerRowIdx = findHeaderRow(sheet);
            Row headerRow = sheet.getRow(headerRowIdx);

            List<String> headers = new ArrayList<>();
            DataFormatter fmt = new DataFormatter();
            for (Cell cell : headerRow) {
                String h = fmt.formatCellValue(cell);
                headers.add(h == null || h.isBlank() ? ("Col " + (cell.getColumnIndex() + 1)) : h);
            }

            Map<String, Integer> columnMap = autoDetectColumns(headers);
            Map<String, String> columnMappingReport = new LinkedHashMap<>();
            columnMap.forEach((field, idx) -> columnMappingReport.put(field, headers.get(idx)));

            List<DidEntry> results = new ArrayList<>();
            for (int r = headerRowIdx + 1; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (row == null) continue;

                String rawDid = cellText(row, columnMap.get("did"), fmt);
                if (rawDid == null || rawDid.isBlank()) continue;

                DidEntry entry = new DidEntry();
                entry.setDid(normalizeDidHex(rawDid));
                entry.setName(cellText(row, columnMap.get("name"), fmt));

                String lenStr = cellText(row, columnMap.get("length"), fmt);
                entry.setDataLength(parseLength(lenStr));

                entry.setReadSessions(parseSessionTokens(cellText(row, columnMap.get("read"), fmt)));

                String writeRaw = cellText(row, columnMap.get("write"), fmt);
                List<String> writeSessions = parseSessionTokens(writeRaw);
                entry.setWriteSessions(writeSessions);

                String secRaw = cellText(row, columnMap.get("security"), fmt);
                entry.setSecurityLevel(normalizeSecurityLevel(secRaw));

                entry.setDefaultValue(orEmpty(cellText(row, columnMap.get("default"), fmt)));

                String rangeRaw = cellText(row, columnMap.get("range"), fmt);
                String[] minMax = parseRange(rangeRaw);
                entry.setMinValue(minMax[0]);
                entry.setMaxValue(minMax[1]);

                // Service type: an explicit IOControl column wins; otherwise
                // fall back to scanning every cell in the row for the phrase
                // "IO control" in free text (some SRDs note it only as a
                // comment, with no dedicated column at all).
                String ioColRaw = cellText(row, columnMap.get("ioControl"), fmt);
                boolean isIoControl = (ioColRaw != null && !ioColRaw.isBlank()
                        && !"NA".equalsIgnoreCase(ioColRaw.trim()));
                if (!isIoControl) {
                    isIoControl = rowContainsIoControlPhrase(row, fmt);
                }
                if (isIoControl) {
                    entry.setServiceType("2F");
                } else if (writeSessions.isEmpty()) {
                    entry.setServiceType("22");
                } else {
                    entry.setServiceType("22_2E");
                }

                results.add(entry);
            }

            if (results.isEmpty()) {
                warnings.add("No DID rows found below the detected header row (row " + (headerRowIdx + 1) + ").");
            }
            long unresolvedLen = results.stream().filter(d -> d.getDataLength() <= 0).count();
            if (unresolvedLen > 0) {
                warnings.add(unresolvedLen + " DID(s) have an unresolved/zero data length — please confirm manually.");
            }

            return new ParseResult(file.getOriginalFilename(), "excel", results, columnMappingReport, warnings);
        }
    }

    private int findHeaderRow(Sheet sheet) {
        for (int r = 0; r <= sheet.getLastRowNum(); r++) {
            Row row = sheet.getRow(r);
            if (row == null) continue;
            boolean anyContent = false;
            for (Cell c : row) {
                if (c.getCellType() != CellType.BLANK) { anyContent = true; break; }
            }
            if (anyContent) return r;
        }
        return 0;
    }

    /**
     * First-match-wins column detection. Iterating keyword-by-keyword and
     * breaking on the first header that matches (rather than scanning all
     * headers and letting a later match overwrite an earlier one) is the
     * fix that stops an ambiguous later column ("Write Support") from
     * silently overriding the correct earlier one ("Write($2E)").
     */
    private Map<String, Integer> autoDetectColumns(List<String> headers) {
        Map<String, Integer> result = new HashMap<>();
        for (Map.Entry<String, List<String>> kw : COLUMN_KEYWORDS.entrySet()) {
            String field = kw.getKey();
            for (String keyword : kw.getValue()) {
                boolean found = false;
                for (int i = 0; i < headers.size(); i++) {
                    if (headers.get(i).toLowerCase().contains(keyword)) {
                        result.put(field, i);
                        found = true;
                        break;
                    }
                }
                if (found) break;
            }
        }
        return result;
    }

    private String cellText(Row row, Integer colIdx, DataFormatter fmt) {
        if (colIdx == null) return null;
        Cell cell = row.getCell(colIdx);
        if (cell == null) return null;
        return fmt.formatCellValue(cell).trim();
    }

    /**
     * DID digits are hex digits, never decimal — even when the "0x" prefix
     * is missing. See class javadoc fix #2 for why this matters.
     */
    String normalizeDidHex(String raw) {
        String v = raw.trim();
        if (v.toLowerCase().startsWith("0x")) {
            return "0x" + v.substring(2).toUpperCase();
        }
        String clean = v.replaceAll("\\s+", "");
        if (clean.matches("^[0-9a-fA-F]+$")) {
            return "0x" + clean.toUpperCase();
        }
        return v; // leave as-is if it doesn't look like hex at all — caller can flag it
    }

    private int parseLength(String raw) {
        if (raw == null || raw.isBlank()) return 0;
        Matcher m = Pattern.compile("(\\d+)").matcher(raw);
        return m.find() ? Integer.parseInt(m.group(1)) : 0;
    }

    /**
     * Splits a session-list cell into tokens and rejects anything that
     * doesn't actually look like a hex session value — the same defensive
     * validation added after a mismapped column once fed garbage free-text
     * ("YES ( Level-01)") into what should have been a clean session list.
     */
    List<String> parseSessionTokens(String raw) {
        if (raw == null || raw.isBlank()) return new ArrayList<>();
        String[] tokens = raw.split("[,\\s]+");
        List<String> valid = new ArrayList<>();
        for (String t : tokens) {
            if (t.isBlank()) continue;
            if (HEX_TOKEN.matcher(t).matches()) {
                valid.add(t.toLowerCase().startsWith("0x") ? t : "0x" + t);
            }
        }
        return valid;
    }

    private String normalizeSecurityLevel(String raw) {
        if (raw == null) return "";
        String s = raw.toLowerCase();
        if (s.contains("eol")) return "level_eol";
        if (s.contains("level") || s.contains("1")) return "level1";
        return "";
    }

    private String[] parseRange(String raw) {
        if (raw == null) return new String[]{"", ""};
        Matcher m = Pattern.compile("(0x[0-9a-fA-F]+|\\d+)\\s*(?:to|-)\\s*(0x[0-9a-fA-F]+|\\d+)", Pattern.CASE_INSENSITIVE)
                .matcher(raw);
        if (m.find()) {
            return new String[]{m.group(1), m.group(2)};
        }
        return new String[]{"", ""};
    }

    private boolean rowContainsIoControlPhrase(Row row, DataFormatter fmt) {
        for (Cell c : row) {
            String text = fmt.formatCellValue(c);
            if (text != null && IO_CONTROL_PHRASE.matcher(text).find()) return true;
        }
        return false;
    }

    private String orEmpty(String s) { return s == null ? "" : s; }
}
