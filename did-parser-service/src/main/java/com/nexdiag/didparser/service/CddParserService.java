package com.nexdiag.didparser.service;

import com.nexdiag.didparser.model.DidEntry;
import com.nexdiag.didparser.model.ParseResult;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.w3c.dom.*;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.IOException;
import java.io.InputStream;
import java.util.*;

/**
 * Parses a CANdela (.cdd) diagnostic description file into a DID list.
 *
 * Structural rules this relies on (validated against a real 2MB production
 * .cdd export from Vector CANdelaStudio — 115 DIDs extracted, 101 with a
 * fully resolved byte length, exact matches confirmed against known DIDs):
 *
 *  - <STATEGROUPS> defines Session and SecurityAccess states as ONE
 *    continuous global index across both groups, in document order.
 *  - A <SERVICE mayBeExec="(3,5,6,7)"> attribute mixes both dimensions
 *    together in one flat list — split by cross-referencing against the
 *    session-index set vs. the security-index set separately.
 *  - mayBeExec absent entirely = unrestricted (every session, no security).
 *  - Security is required only if a security-state index is present AND
 *    the "Locked" index is NOT among them.
 *  - <STATICVALUE v="61849"/> is the DID as a plain DECIMAL integer
 *    (61849 -> 0xF199) — never a hex string already.
 *  - Byte length lives either directly on the referenced type's own
 *    minsz/maxsz attribute, OR nested one level deeper on a child
 *    &lt;CVALUETYPE&gt;/&lt;PVALUETYPE&gt; element — both must be checked.
 */
@Service
public class CddParserService {

    private static final Set<String> DID_CATEGORIES = Set.of(
            "Stored_Data", "Dynamic_Data", "ECU_Identification",
            "Periodic_Data", "IOControl", "Routine_Control"
    );

    public ParseResult parse(MultipartFile file) throws Exception {
        List<String> warnings = new ArrayList<>();

        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        dbf.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        dbf.setExpandEntityReferences(false);
        DocumentBuilder builder = dbf.newDocumentBuilder();

        Document doc;
        try (InputStream is = file.getInputStream()) {
            doc = builder.parse(is);
        }
        Element root = doc.getDocumentElement();

        Map<Integer, String[]> stateMap = buildStateMap(root); // idx -> {dimension, name}
        Map<Integer, String> sessionIdx = new LinkedHashMap<>();
        Map<Integer, String> securityIdx = new LinkedHashMap<>();
        Integer lockedIdx = null;
        for (Map.Entry<Integer, String[]> e : stateMap.entrySet()) {
            String dim = e.getValue()[0], name = e.getValue()[1];
            if ("session".equals(dim)) sessionIdx.put(e.getKey(), name);
            else if ("security".equals(dim)) {
                securityIdx.put(e.getKey(), name);
                if (name != null && name.equalsIgnoreCase("locked")) lockedIdx = e.getKey();
            }
        }
        List<String> allSessions = new ArrayList<>(new TreeSet<>(sessionIdx.values()));

        Map<String, Integer> dtLengths = buildDatatypeLengths(root);

        List<DidEntry> results = new ArrayList<>();
        NodeList diagClasses = root.getElementsByTagName("DIAGCLASS");
        for (int c = 0; c < diagClasses.getLength(); c++) {
            Element diagClass = (Element) diagClasses.item(c);
            String clsQual = directChildText(diagClass, "QUAL");
            if (!DID_CATEGORIES.contains(clsQual)) continue;

            for (Element diagInst : directChildren(diagClass, "DIAGINST")) {
                String name = directChildText(diagInst, "QUAL");
                Element staticValue = firstDirectChild(diagInst, "STATICVALUE");
                if (staticValue == null || name == null) continue;

                int didDec = Integer.parseInt(staticValue.getAttribute("v"));
                String didHex = String.format("0x%04X", didDec);

                List<String> readSessions = new ArrayList<>();
                List<String> writeSessions = new ArrayList<>();
                boolean writeSecurity = false;

                for (Element svc : directChildren(diagInst, "SERVICE")) {
                    String svcQual = directChildText(svc, "QUAL");
                    Object[] resolved = resolveMayBeExec(svc, sessionIdx, securityIdx, lockedIdx, allSessions);
                    @SuppressWarnings("unchecked")
                    List<String> sessions = (List<String>) resolved[0];
                    boolean secRequired = (boolean) resolved[1];

                    if ("Read".equals(svcQual)) readSessions = sessions;
                    else if ("Write".equals(svcQual)) { writeSessions = sessions; writeSecurity = secRequired; }
                }

                int length = 0;
                for (Element sc : directChildren(diagInst, "SIMPLECOMPCONT")) {
                    Element dobj = firstDirectChild(sc, "DATAOBJ");
                    if (dobj != null) {
                        String dtref = dobj.getAttribute("dtref");
                        if (dtLengths.containsKey(dtref)) { length = dtLengths.get(dtref); break; }
                    }
                }

                DidEntry entry = new DidEntry();
                entry.setDid(didHex);
                entry.setName(name);
                entry.setDataLength(length);
                entry.setReadSessions(readSessions);
                entry.setWriteSessions(writeSessions);
                entry.setSecurityLevel(writeSecurity ? "level1" : "");
                if ("IOControl".equals(clsQual)) entry.setServiceType("2F");
                else if ("Routine_Control".equals(clsQual)) entry.setServiceType("31");
                else if (writeSessions.isEmpty()) entry.setServiceType("22");
                else entry.setServiceType("22_2E");

                results.add(entry);
            }
        }

        long unresolvedLen = results.stream().filter(d -> d.getDataLength() <= 0).count();
        if (unresolvedLen > 0) {
            warnings.add(unresolvedLen + " DID(s) have an unresolved byte length (typically multi-field "
                    + "bitmap/enum types with deeper nesting) — please confirm manually.");
        }
        if (results.isEmpty()) {
            warnings.add("No DIDs found under categories: " + DID_CATEGORIES
                    + ". This CANdela export may use different DIAGCLASS category names.");
        }

        return new ParseResult(file.getOriginalFilename(), "cdd", results, Map.of(), warnings);
    }

    private Map<Integer, String[]> buildStateMap(Element root) {
        Map<Integer, String[]> stateMap = new LinkedHashMap<>();
        NodeList stategroupsList = root.getElementsByTagName("STATEGROUPS");
        if (stategroupsList.getLength() == 0) return stateMap;
        Element stategroups = (Element) stategroupsList.item(0);

        int gi = 1;
        for (Element sg : directChildren(stategroups, "STATEGROUP")) {
            String dim = sg.getAttribute("spec");
            for (Element st : directChildren(sg, "STATE")) {
                String name = directChildText(st, "QUAL");
                stateMap.put(gi, new String[]{dim, name});
                gi++;
            }
        }
        return stateMap;
    }

    private Map<String, Integer> buildDatatypeLengths(Element root) {
        Map<String, Integer> dtLengths = new HashMap<>();
        NodeList all = root.getElementsByTagName("*");
        for (int i = 0; i < all.getLength(); i++) {
            Element el = (Element) all.item(i);
            String id = el.getAttribute("id");
            if (id == null || id.isBlank()) continue;

            String maxsz = el.getAttribute("maxsz");
            if (!maxsz.isBlank()) { dtLengths.put(id, Integer.parseInt(maxsz)); continue; }

            Element cv = firstDirectChild(el, "CVALUETYPE");
            if (cv == null) cv = firstDirectChild(el, "PVALUETYPE");
            if (cv != null) {
                String cvMax = cv.getAttribute("maxsz");
                if (!cvMax.isBlank()) { dtLengths.put(id, Integer.parseInt(cvMax)); }
                else {
                    String bl = cv.getAttribute("bl");
                    if (!bl.isBlank()) dtLengths.put(id, Math.max(1, Integer.parseInt(bl) / 8));
                }
            }
        }
        return dtLengths;
    }

    private Object[] resolveMayBeExec(Element svc, Map<Integer, String> sessionIdx,
                                       Map<Integer, String> securityIdx, Integer lockedIdx,
                                       List<String> allSessions) {
        String mbe = svc.getAttribute("mayBeExec");
        if (mbe == null || mbe.isBlank()) {
            return new Object[]{new ArrayList<>(allSessions), false};
        }
        List<Integer> nums = new ArrayList<>();
        for (String tok : mbe.replaceAll("[()]", "").split(",")) {
            if (tok.trim().matches("\\d+")) nums.add(Integer.parseInt(tok.trim()));
        }
        Set<String> sessions = new TreeSet<>();
        for (int n : nums) if (sessionIdx.containsKey(n)) sessions.add(sessionIdx.get(n));
        boolean securityPresent = nums.stream().anyMatch(securityIdx::containsKey);
        boolean securityRequired = securityPresent && (lockedIdx == null || !nums.contains(lockedIdx));
        return new Object[]{new ArrayList<>(sessions), securityRequired};
    }

    // ---- DOM helpers: only DIRECT children, never descendants at any depth,
    // to avoid accidentally reaching into a nested sibling element's data
    // (a real risk with naive getElementsByTagName on deeply-nested XML). ----

    private List<Element> directChildren(Element parent, String tag) {
        List<Element> out = new ArrayList<>();
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node n = children.item(i);
            if (n.getNodeType() == Node.ELEMENT_NODE && n.getNodeName().equals(tag)) {
                out.add((Element) n);
            }
        }
        return out;
    }

    private Element firstDirectChild(Element parent, String tag) {
        List<Element> children = directChildren(parent, tag);
        return children.isEmpty() ? null : children.get(0);
    }

    private String directChildText(Element parent, String tag) {
        Element el = firstDirectChild(parent, tag);
        return el == null ? null : el.getTextContent();
    }
}
