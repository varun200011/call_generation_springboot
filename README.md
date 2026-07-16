# NexDiag Microservices

A re-architecture of the original browser-based NexDiag tool (SRD Excel/.cdd
→ CAPL UDS test generation → CANoe log → interactive report) from a
single-page client-side JavaScript application into independently
deployable Spring Boot microservices behind an API gateway.

## ⚠️ Before you run this

**This project was written in a sandboxed environment with no access to
Maven Central**, so the 4 Spring Boot services could not actually be
compiled or run there. The **frontend is a different story** — see
"How the frontend was actually validated" below for what I could and did
test directly.

For the backend: I validated everything possible offline (every
`pom.xml`/`.yml` is well-formed, every `.java` file has balanced
braces/parens, and the business logic is a careful port of code already
proven correct in the original JS/Python versions — the DID
hex-normalization fix, first-match-wins column detection, "always route
through Default" session-switching, and the `AUTO SEC PASS/FAIL`
log-parsing fix all carry over deliberately).

**Run `mvn clean install` yourself first**, on a machine with normal
internet access, before relying on the backend for a demo or interview —
treat it as a strong first draft, not a guaranteed-working artifact.

## Architecture

```
┌─────────────┐     ┌──────────────────────┐     ┌─────────────────────────┐
│   Browser     │────▶│    API Gateway        │────▶│  did-parser-service       │  :8081
│  (nginx-served│     │  (Spring Cloud        │     │  Excel + CDD parsing       │
│   frontend)   │     │   Gateway)  :8080     │     └─────────────────────────┘
│     :3000     │     │                      │────▶┌─────────────────────────┐
└─────────────┘     │                      │     │  capl-generator-service    │  :8082
                     │                      │     │  UDS test-case + CAPL gen  │
                     │                      │     └─────────────────────────┘
                     │                      │────▶┌─────────────────────────┐
                     │                      │     │  report-service            │  :8083
                     └──────────────────────┘     │  CANoe log parsing         │
                                                    └─────────────────────────┘
```

- **frontend** — 3 static pages (Home, Generator, Report), same visual design
  as the original browser-only tool, served via nginx. All parsing/generation
  now happens server-side — the browser only renders and calls the API.
- **api-gateway** — single entry point on port 8080. Routes by path prefix
  to whichever backend service owns that concern; the frontend never needs
  to know the services exist on separate ports.
- **did-parser-service** — `POST /api/dids/parse-excel` and
  `POST /api/dids/parse-cdd` (multipart file upload) → structured DID list.
- **capl-generator-service** — `POST /api/capl/generate` (DID list + project
  config as JSON) → generated test cases + CAPL source text.
- **report-service** — `POST /api/reports/parse` (multipart log file) →
  parsed test results + pass/fail summary.

Each backend service is independently buildable, testable, and deployable —
you could scale `capl-generator-service` to more instances under load
without touching the others, or redeploy the log parser with a bug fix
without restarting the generator.

## How the frontend was actually validated

Unlike the backend, I could genuinely test the frontend end-to-end —
Node + jsdom are available offline, so I loaded both `generator.html` and
`report.html` in a real DOM, mocked `fetch()` to return realistic
responses matching the exact Java DTO field names (camelCase, confirmed
by reading the actual `@Get` methods in each model class), and drove the
real page functions — not simplified test doubles:

**Generator page**: simulated a file upload → confirmed the DID table
rendered 2 rows with correct values → simulated editing a cell via its
actual `onchange` handler → confirmed the underlying state updated
correctly → simulated clicking Generate → confirmed the stat cards,
breakdown table, and CAPL output all rendered → simulated the download
click. Zero JavaScript errors thrown, verified via a DOM-level error
listener, not just "it didn't crash while I watched."

**Report page**: simulated a log upload → confirmed KPI cards and the
results table rendered → switched to the Failures tab and confirmed
filtering actually reduced 5 rows to the correct 2 → typed into the search
box and confirmed it correctly filtered to 1 matching row → triggered a
sort and confirmed no errors.

One real bug this caught during development: `let`/`const` variables
declared at the top level of a `<script>` tag do **not** attach to
`window` (only `var` and function declarations do) — so a first draft of
the test harness that tried to read `dom.window.dids` directly silently
got `undefined` instead of the actual array. Fixed by reading state via
`window.eval('dids')` instead. Worth knowing if you extend these tests
further.

This is a meaningfully different (and stronger) confidence level than the
backend gets in this handoff — the frontend's actual logic has been
exercised against realistic data, not just read for syntax errors.

## Running it

### With Docker Compose (recommended — runs everything, frontend included)
```bash
mvn clean install                 # build all 4 backend jars first
docker compose up --build
```
Then open **http://localhost:3000** in your browser — that's the actual
app: drag-and-drop your Excel/CDD file, review the DID table, hit Generate,
download the `.can` file. Open the Report Tool page from the same nav to
drop a CANoe log and see the dashboard.

The API gateway itself is still directly reachable on `http://localhost:8080`
if you want to call it with curl/Postman instead of the UI.

### Locally without Docker
```bash
mvn clean install
java -jar did-parser-service/target/did-parser-service.jar &
java -jar capl-generator-service/target/capl-generator-service.jar &
java -jar report-service/target/report-service.jar &
java -jar api-gateway/target/api-gateway.jar &

# Serve the frontend with any static file server, e.g.:
cd frontend && python3 -m http.server 3000
```
(Change the gateway's `application.yml` route hosts from the Docker
service names to `localhost` if running the backend this way.)

## Example requests

```bash
# Parse an SRD Excel sheet
curl -F "file=@myproject.xlsx" http://localhost:8080/api/dids/parse-excel

# Parse a CANdela file instead
curl -F "file=@myproject.cdd" http://localhost:8080/api/dids/parse-cdd

# Generate CAPL from a DID list + config
curl -X POST http://localhost:8080/api/capl/generate \
  -H "Content-Type: application/json" \
  -d '{"config":{"projectName":"Hero_ACJB","sessDefault":"0x01","sessProgramming":"0x02","sessExtended":"0x03"},
       "dids":[{"did":"0xF199","name":"PROGRAMMING_DATE_DID","dataLength":4,
                "readSessions":["0x01","0x02","0x03"],"writeSessions":["0x02","0x03"],
                "securityLevel":"level1"}]}'

# Parse a CANoe Write Window log
curl -F "file=@hero_latest_capl.txt" http://localhost:8080/api/reports/parse
```

## What's implemented vs. what's next

This is an honest scope, not a claim of 1:1 feature parity with the
original tool — worth knowing going into an interview so you can speak to
both what exists and what the natural next steps would be:

**Implemented** (the majority of real-world test volume):
- Excel and CDD parsing, including the specific fixes found against real
  production files (DID hex normalization, first-match-wins column
  detection, garbage-token rejection on mismapped columns)
- Read tests (positive) per configured session
- Write tests (with/without security unlock) per configured session
- Session-switch preconditions, always routed through Default
- CANoe log parsing into structured pass/fail results, including the
  security-unlock-specific `AUTO SEC PASS/FAIL` log format

**Natural next phase** (same template-building pattern, just more of it):
- IO Control (`0x2F`) and Routine Control (`0x31`) test generation
- Multi-frame ISO-TP handling with BlockSize-aware flow control
- EOL entry sequences
- Negative-response variants beyond the core write-without-unlock case
  (wrong-length, out-of-range, not-supported)
- Persisting parsed DIDs/generated suites/report results to a database
  instead of being stateless request/response calls
- Auth (who can generate/view what) if this becomes a shared team tool

## Resume material

If you want to describe this project on a resume, here's language that's
accurate to what's actually built (not inflated):

> **NexDiag Microservices** — Re-architected a browser-based automotive
> diagnostic test-generation tool into a full-stack Spring Boot
> microservices platform (Java 21). Designed 3 independently deployable
> REST services (Excel/XML diagnostic-file parsing via Apache POI, UDS
> test-case generation, CAPL log parsing) behind a Spring Cloud Gateway,
> with a JavaScript frontend consuming the APIs, all containerized and
> orchestrated with Docker Compose. Ported and preserved several
> data-correctness fixes from the original implementation (hex-vs-decimal
> identifier normalization, first-match-wins column auto-detection,
> session-state routing rules validated against real ECU behavior).

For an interview, the strongest thing you can do is be ready to explain
**why** each fix mattered (the actual bugs they solved) and **why**
microservices here specifically (independent scaling/deployment of the
parsing vs. generation vs. reporting concerns) rather than just naming the
technologies — that's what separates "used Spring Boot" from actually
understanding the tradeoff.
