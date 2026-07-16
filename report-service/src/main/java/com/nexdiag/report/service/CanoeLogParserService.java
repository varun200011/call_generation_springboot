package com.nexdiag.report.service;

import com.nexdiag.report.model.TestResult;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses a CANoe Write Window log (CAPL-tagged trace) into structured
 * TestResult rows.
 *
 * This is a direct port of the browser tool's log parser, carrying
 * forward a specific fix found the hard way: security-unlock test cases
 * are handled by a different CAPL code path than normal tests, and log
 * their outcome as "AUTO SEC PASS" / "AUTO SEC FAIL: ..." / "AUTO SEC
 * TIMEOUT" instead of the usual "RESULT:PASS" / "RESULT:FAIL" — a naive
 * parser that only recognizes "RESULT:" lines silently drops every
 * security-unlock test from the report, INCLUDING real failures, with no
 * visible sign anything is missing (the total test count just comes out
 * lower than expected). This parser recognizes both formats.
 */
@Service
public class CanoeLogParserService {

    private static final Pattern TEST_LINE = Pattern.compile("^\\s*CAPL[\\t ]+(.*)$");
    private static final Pattern AUTO_SEC_LINE = Pattern.compile(
            "^AUTO SEC (PASS|FAIL|TIMEOUT)", Pattern.CASE_INSENSITIVE);

    public List<TestResult> parse(String rawLog) {
        String[] lines = rawLog.split("\\r?\\n");

        List<TestResult> tests = new ArrayList<>();
        TestResult current = null;
        List<String> pendingResponses = new ArrayList<>();

        for (String rawLine : lines) {
            Matcher tm = TEST_LINE.matcher(rawLine);
            if (!tm.matches()) continue;
            String content = tm.group(1).trim();
            if (content.isEmpty()) continue;

            // Security-unlock outcome lines — must be checked before the
            // generic KEY:VALUE split below, since they don't follow that
            // shape at all.
            Matcher autoSec = AUTO_SEC_LINE.matcher(content);
            if (autoSec.find()) {
                if (current == null) continue;
                String kind = autoSec.group(1).toUpperCase();
                if ("PASS".equals(kind)) {
                    current.setRawResult("PASS (security unlock)");
                } else if ("TIMEOUT".equals(kind)) {
                    current.setRawResult("FAIL timeout (security unlock)");
                } else {
                    current.setRawResult("FAIL " + content.replaceFirst("(?i)^AUTO SEC FAIL:\\s*", ""));
                }
                if (current.getExpected() == null || current.getExpected().isBlank()) {
                    current.setExpected("POS(67 xx) seed/key exchange");
                }
                pendingResponses.add(content);
                current.setResponse(String.join(" | ", pendingResponses));
                continue;
            }

            String key, value;
            if (content.contains(":")) {
                int i = content.indexOf(':');
                key = content.substring(0, i).trim().toUpperCase();
                value = content.substring(i + 1).trim();
            } else {
                String[] parts = content.split("\\s+", 2);
                if (parts.length < 2) continue;
                key = parts[0].toUpperCase();
                value = parts[1].trim();
            }

            if ("TEST".equals(key)) {
                if (current != null && keep(current)) tests.add(current);
                current = new TestResult();
                pendingResponses = new ArrayList<>();
                Matcher idxM = Pattern.compile("(\\d+)\\s*(?:/|of)\\s*(\\d+)", Pattern.CASE_INSENSITIVE).matcher(value);
                if (idxM.find()) current.setIndex(Integer.parseInt(idxM.group(1)));
                continue;
            }
            if (current == null) continue;

            switch (key) {
                case "NAME" -> current.setName(value);
                case "DESC", "DESCRIPTION" -> { if (current.getName() == null) current.setName(value); }
                case "CATEGORY" -> current.setCategory(value);
                case "REQ" -> current.setRequest(value);
                case "EXP" -> current.setExpected(value);
                case "RSP" -> {
                    pendingResponses.add(value);
                    current.setResponse(String.join(" | ", pendingResponses));
                }
                case "RESULT" -> {
                    current.setRawResult(value);
                    Matcher expM = Pattern.compile("Expected\\s+([0-9A-Fa-f][0-9A-Fa-f\\s]+)").matcher(value);
                    if (expM.find() && (current.getExpected() == null || current.getExpected().isBlank())) {
                        current.setExpected(expM.group(1).trim());
                    }
                }
                default -> { /* ignore unrecognized tags */ }
            }
        }
        if (current != null && keep(current)) tests.add(current);

        // Deduplicate by test index — a later occurrence of the same index
        // (e.g. from a re-run) wins, matching the browser tool's behavior.
        Map<Integer, TestResult> byIndex = new LinkedHashMap<>();
        for (TestResult t : tests) byIndex.put(t.getIndex(), t);

        List<TestResult> results = new ArrayList<>(byIndex.values());
        results.sort(Comparator.comparingInt(TestResult::getIndex));
        for (TestResult r : results) {
            r.setStatus(classify(r.getRawResult()));
        }
        return results;
    }

    private boolean keep(TestResult t) {
        return t.getName() != null && !t.getName().isBlank();
    }

    private String classify(String rawResult) {
        if (rawResult == null || rawResult.isBlank()) return "UNKNOWN";
        String upper = rawResult.toUpperCase();
        if (upper.startsWith("PASS")) return "PASSED";
        if (upper.contains("WARN") || upper.contains("NEGATIVE")) return "WARNING";
        return "FAILED";
    }
}
