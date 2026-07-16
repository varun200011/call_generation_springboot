package com.nexdiag.caplgen.service;

import com.nexdiag.caplgen.model.DidEntry;
import com.nexdiag.caplgen.model.ProjectConfig;
import com.nexdiag.caplgen.model.TestCase;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Generates UDS test cases and their corresponding CAPL source, given a
 * project config and a DID list.
 *
 * This implements the core test methodology validated extensively in the
 * original browser-based generator:
 *
 *  - Every session change is always routed through Default first, never
 *    a direct diagonal switch (e.g. Programming -> Extended). Several
 *    real ECUs reject a direct switch between two non-default sessions;
 *    always bouncing through Default first is the only sequence that
 *    reliably works across ECU implementations.
 *  - A write test WITHOUT unlocking security is generated whenever a
 *    security level is configured, confirming the ECU correctly rejects
 *    it (NEG 7F 2E 33) before the "properly unlocked" write is tested.
 *  - Security unlock happens directly in whatever session the write
 *    itself needs — not forced through a specific session — since some
 *    ECUs accept the seed/key exchange in more than one session.
 *
 * Scope note: this implements the READ/WRITE/SECURITY core (the majority
 * of real-world test volume). IO Control (0x2F), Routine Control (0x31),
 * multi-frame ISO-TP handling, and EOL entry sequences from the original
 * tool are a natural next phase, following the exact same case-by-case
 * template-building pattern already established here.
 */
@Service
public class CaplTemplateEngine {

    public List<TestCase> generateTestCases(ProjectConfig config, List<DidEntry> dids) {
        List<TestCase> cases = new ArrayList<>();
        int[] idCounter = {0};

        String currentSession = config.getSessDefault();

        for (DidEntry did : dids) {
            currentSession = switchToSessionIfNeeded(cases, idCounter, config, currentSession, config.getSessDefault());

            // ---- READ tests: one per configured read session ----
            for (String sess : did.getReadSessions()) {
                currentSession = switchToSessionIfNeeded(cases, idCounter, config, currentSession, sess);
                cases.add(new TestCase(
                        ++idCounter[0], "read_pos",
                        did.getDid() + " read in " + sessionName(config, sess) + " -> POS",
                        "22 " + didHiLo(did.getDid()),
                        "POS(62 " + didHiLo(did.getDid()) + ") Len=" + (did.getDataLength() + 3),
                        did.getDid()
                ));
            }

            // ---- WRITE tests: one sequence per configured write session ----
            for (String sess : did.getWriteSessions()) {
                currentSession = switchToSessionIfNeeded(cases, idCounter, config, currentSession, sess);

                boolean needsSecurity = did.getSecurityLevel() != null && !did.getSecurityLevel().isBlank();

                if (needsSecurity) {
                    cases.add(new TestCase(
                            ++idCounter[0], "write_no_unlock",
                            did.getDid() + " write WITHOUT unlock in " + sessionName(config, sess) + " -> NEG 7F 2E 33",
                            "2E " + didHiLo(did.getDid()) + " " + fillerBytes(did.getDataLength()),
                            "NEG(7F 2E 33)",
                            did.getDid()
                    ));
                    cases.add(new TestCase(
                            ++idCounter[0], "security_unlock",
                            "SECURITY unlock " + did.getSecurityLevel() + " in " + sessionName(config, sess),
                            "27 01",
                            "POS(67 01 <seed>) then 27 02 <key> -> POS(67 02)",
                            did.getDid()
                    ));
                }

                cases.add(new TestCase(
                        ++idCounter[0], "write_after_unlock",
                        did.getDid() + " write" + (needsSecurity ? " after unlock" : "")
                                + " in " + sessionName(config, sess) + " -> POS",
                        "2E " + didHiLo(did.getDid()) + " " + fillerBytes(did.getDataLength()),
                        "POS(6E " + didHiLo(did.getDid()) + ")",
                        did.getDid()
                ));
            }
        }

        return cases;
    }

    /** Routes every session change through Default, never a direct diagonal switch. */
    private String switchToSessionIfNeeded(List<TestCase> cases, int[] idCounter, ProjectConfig config,
                                            String currentSession, String targetSession) {
        if (currentSession.equalsIgnoreCase(targetSession)) return currentSession;

        if (!currentSession.equalsIgnoreCase(config.getSessDefault())
                && !targetSession.equalsIgnoreCase(config.getSessDefault())) {
            cases.add(new TestCase(
                    ++idCounter[0], "session_switch",
                    "PRECOND Return to Default (required before session change)",
                    "10 " + config.getSessDefault().replace("0x", ""),
                    "POS(50 " + config.getSessDefault().replace("0x", "") + ")",
                    ""
            ));
        }
        if (!targetSession.equalsIgnoreCase(config.getSessDefault()) || !currentSession.equalsIgnoreCase(config.getSessDefault())) {
            cases.add(new TestCase(
                    ++idCounter[0], "session_switch",
                    "PRECOND Set " + sessionName(config, targetSession) + " session",
                    "10 " + targetSession.replace("0x", ""),
                    "POS(50 " + targetSession.replace("0x", "") + ")",
                    ""
            ));
        }
        return targetSession;
    }

    private String sessionName(ProjectConfig config, String sess) {
        if (sess.equalsIgnoreCase(config.getSessDefault())) return "Default";
        if (sess.equalsIgnoreCase(config.getSessProgramming())) return "Programming";
        if (sess.equalsIgnoreCase(config.getSessExtended())) return "Extended";
        return sess;
    }

    private String didHiLo(String didHex) {
        String clean = didHex.replaceFirst("(?i)^0x", "").toUpperCase();
        while (clean.length() < 4) clean = "0" + clean;
        return clean.substring(0, 2) + " " + clean.substring(2, 4);
    }

    private String fillerBytes(int length) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.max(1, length); i++) {
            if (i > 0) sb.append(" ");
            sb.append("00");
        }
        return sb.toString();
    }

    /** Full breakdown by test-case type — same idea as the browser tool's export screen. */
    public Map<String, Integer> breakdown(List<TestCase> cases) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (TestCase tc : cases) {
            counts.merge(tc.getType(), 1, Integer::sum);
        }
        return counts;
    }

    /**
     * Renders the generated test cases into an actual CAPL source file —
     * a `variables` block, a dispatch `switch` over test-case IDs, and a
     * minimal test-runner skeleton. This mirrors the shape of the original
     * generated .can files (one `case N:` block per test case) without
     * yet including the full runtime harness (ISO-TP, TesterPresent,
     * response-pending retry) from the original tool — see class javadoc
     * for what's in scope for this phase vs. planned next.
     */
    public String renderCapl(ProjectConfig config, List<TestCase> cases) {
        StringBuilder sb = new StringBuilder();
        sb.append("/* AUTO-GENERATED CAPL UDS TEST SUITE\n");
        sb.append("   Project: ").append(config.getProjectName())
          .append(" | Total TCs: ").append(cases.size()).append("\n");
        sb.append("   Channel: ").append(config.getCanChannel())
          .append(" Tx: ").append(config.getTxId())
          .append(" Rx: ").append(config.getRxId()).append(" */\n\n");

        sb.append("variables\n{\n");
        sb.append("  message ").append(config.getCanChannel()).append(".").append(config.getTxId()).append(" req;\n");
        sb.append("  int tcIndex=0, tcCount=").append(cases.size()).append(";\n");
        sb.append("  int passCount=0, failCount=0;\n");
        sb.append("}\n\n");

        sb.append("void loadTestcase(int id)\n{\n  switch(id)\n  {\n");
        for (TestCase tc : cases) {
            sb.append("    case ").append(tc.getId()).append(": // ").append(tc.getName()).append("\n");
            sb.append("      // REQ: ").append(tc.getRequest()).append("\n");
            sb.append("      // EXP: ").append(tc.getExpected()).append("\n");
            sb.append("    break;\n");
        }
        sb.append("  }\n}\n");

        return sb.toString();
    }
}
