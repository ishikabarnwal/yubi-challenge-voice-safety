# Architecture

VoiceGuard is one Spring Boot application with a React UI. The audit logic itself is plain Java with no
framework inside it, so the same code runs behind the REST API, from the command line and in tests.

## Components

```mermaid
flowchart LR
    UI[React dashboard] -->|POST /api/audit JSONL| API[REST API]
    CLI[CLI: audit / evaluate / benchmark / demo] --> Reader
    API --> Reader[JsonlCallReader]
    Reader -->|valid call| Engine[AuditEngine]
    Reader -->|broken line| Q[QUARANTINE report]
    Policy[policy.json] --> Loader[PolicyLoader + validation]
    Loader --> Engine
    Engine --> R1[10 rules]
    R1 --> Text[text helpers: phrases, negation, digits, Luhn, Verhoeff]
    Engine --> Reports[CallReport per line + AuditSummary]
    Q --> Reports
```

| Component | Job |
|---|---|
| `JsonlCallReader` | Turns each non-blank line into a valid `Call` or a quarantined entry with a reason. Never throws, never skips a line. |
| `PolicyLoader` | Reads `policy.json` and checks every field at startup (missing rules, bad severities, empty lists, invalid phrases, bad times). A bad policy stops the app with a message naming the field. |
| Rules | One class per rule, each with one method `check(call)` that returns violations. Rules are stateless, so all threads share them. |
| Text helpers | `PhraseMatcher` (case-insensitive phrases, `*` word endings, `...` gaps), `NegationDetector` ("we never ask..."), `DigitRunFinder` (spaced, spoken and Devanagari digits), `Luhn`, `Verhoeff`/`AadhaarCheck`. All return positions in the original text. |
| `AuditEngine` | Runs every enabled rule on a call, decides the verdict and risk score, and audits many calls in parallel. |
| REST API | `POST /api/audit`, `POST /api/audit/file`, `GET /api/policy`, `GET /api/sample`, `GET /api/health`. Thin: it only reads, calls the engine and returns JSON. |
| CLI and bench | `audit`, `generate`, `evaluate`, `benchmark`, `demo`. Runs without starting Spring, so it starts fast. |
| UI | Upload, paste or load sample calls; see the verdict split, the calls sorted worst first, and each transcript with the evidence highlighted. Card and Aadhaar digits are masked on screen. |

## How one call is audited

1. **Read.** The line is parsed. If it is not valid JSON, or a required field is missing or wrong (call_id,
   start_time with a UTC offset, a non-empty turns list, speaker agent/customer, text), the line becomes
   QUARANTINE with a reason and risk 100.
2. **Check.** Each enabled rule runs inside its own `try/catch`. A rule that throws is recorded in
   `rule_errors`; the other rules still run.
3. **Find evidence.** A rule finds a phrase or number and builds the violation through one helper that cuts
   `evidence = text.substring(start, end)` from the turn, so evidence can never be made up.
4. **Decide.** Any CRITICAL or HIGH violation: FAIL. Otherwise any MEDIUM violation or any rule error: REVIEW.
   Otherwise PASS. Risk score = sum of severity weights, capped at 100.
5. **Order.** Violations are sorted by turn, then start, then rule id, so the report is deterministic.

If anything outside the rules throws while auditing a call, the call becomes REVIEW with `rule_errors: ["ENGINE"]`
and risk 100. There is no path that turns an error into PASS.

## Concurrency

`auditAll(lines, threads)` submits one task per call to a fixed thread pool and collects the results in
submission order, so the output order always equals the input order. Calls, policies and rules are immutable
records or stateless classes, so threads share nothing that can change. With `threads = 1` it is a plain loop;
the invariant test checks that 1, 2, 8 and 16 threads give identical reports.

## Text matching in one paragraph

Phrases come from `policy.json`. Matching ignores case, needs whole words, and allows spaces or punctuation
between words. A word ending in `*` matches any ending (`guarantee*` matches "guaranteed"). `...` between two words
allows up to four words in between inside the same clause (`guarantee* ... return*` matches "guarantee you a 12
percent return"). A match is ignored when a negation cue ("not", "never", "nahi", "nobody") appears in the five words
before it in the same clause, or inside a `...` gap. Clauses end at `. , ; ! ? ।` and words like "but", "then",
"toh", "warna". Insults are never negated ("don't be an idiot" is still abuse).

## Evaluation data

The generator builds labelled synthetic calls from template banks, with a fixed seed:

| Bank | Used for |
|---|---|
| `generator_templates.json` (tuning) | Building the policy; also holds a "paraphrase" tier of deliberately unusual wordings |
| `validation_templates.json` | First held-out check; its errors then guided the second version of the matching |
| `test_templates.json` | Written and frozen before that change, used only to report the final numbers |

Labels come from what the generator injected, never from running the rules.
