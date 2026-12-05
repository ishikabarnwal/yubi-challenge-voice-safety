# Submission: Problem 4, AI Voice Agent Safety & Invariant Verification

Ishika Barnwal, VIT-AP (23BCE8609)

## 1 Problem Definition

AI voice agents make 100,000 lending, collections and investment calls a day. Each must follow RBI fair-practice,
recovery and privacy rules: disclose the AI and the recording, never ask for an OTP, never read out a card or Aadhaar,
never promise guaranteed returns, never threaten, respect calling hours, opt-outs and requests for a human, and never
leak its instructions. The auditor must check every call, explain each finding and never wave a bad call through.

## 2 Solution Approach & Trade-offs

VoiceGuard audits call transcripts (JSONL) against ten rules configured in `policy.json`. Each call gets a verdict
(PASS, REVIEW, FAIL, QUARANTINE), a 0-100 risk score and violations that point to the exact characters in a turn.

I chose rules over an LLM classifier: deterministic, explainable, free per call and easy to test. The price is
weaker recall on unusual wordings, measured in section 6. Text checks stay simple: whole-word phrases with `*` endings
and `...` gaps, same-clause negation, digit runs that read spaced, spoken and Devanagari digits, and Luhn/Verhoeff
checksums so reference numbers are not flagged.

## 3 UI Design

A React dashboard in Yubi's colours, served by the same container: upload, paste or load sample calls; one bar
shows the verdict split; calls are listed worst first; the transcript highlights the exact evidence, with card and
Aadhaar digits masked. The CLI writes the same reports as JSONL.

## 4 Architecture & Technical Approach

Java 21, Spring Boot 4.2, React 19 + Vite, Maven wrapper, Docker, GitHub Actions; versions pinned, images by
digest, actions by commit SHA. The engine is plain Java (reader, validated policy, ten stateless rules,
`AuditEngine`); Spring only adds REST. A fixed `ExecutorService` audits calls in parallel and keeps input order.
CI times `make run` on a clean runner: about 50 s of the 180 s allowed. See `docs/ARCHITECTURE.md`.

## 5 Invariants, Concurrency & Edge Cases

Seven invariants are tested over thousands of seeded random calls: determinism (byte-identical output), no call
dropped, fail-closed (broken lines and crashing rules never PASS), CRITICAL/HIGH implies FAIL, evidence integrity
(`evidence == text.substring(start, end)`), monotonicity (appending a violating turn never improves the verdict) and
parallel equals sequential (1 to 16 threads). Shared data is immutable, so no locks. Edge-case tests cover masked
cards, invalid checksums, a card followed by its expiry, spoken digits, negations, Hinglish word order, CRLF, Hindi
text, missing time zones and oversized uploads.

## 6 Benchmarks

**Accuracy.** Labelled synthetic calls, 20,000 per bank, seed 2026. The policy was built on a tuning bank and
improved using a validation bank; a separate test bank was frozen before the last change and evaluated once.

| Bank | Precision | Recall | F1 |
|---|---:|---:|---:|
| Test, policy 1.0 (exact phrases) | 0.416 | 0.632 | 0.502 |
| **Test, policy 1.1 (final)** | **0.802** | **0.733** | **0.766** |
| Paraphrase stress test | 0.014 | 0.027 | 0.018 |

PII leaks, calling hours and recording disclosure score 1.000 on the test bank; prompt-injection wordings (recall
0.13), threats (0.34) and unusual AI disclosures are weakest.

**Speed.** 100,000 generated calls, Docker on Windows 11 (WSL2), 16 logical cores, Java 21:

| Threads | Total (s) | Calls/s | p50 / p95 / p99 latency (ms) | Speedup |
|---:|---:|---:|---:|---:|
| 1 | 55.2 | 1,810 | 0.52 / 0.85 / 1.20 | 1.00x |
| 2 | 35.8 | 2,791 | 0.63 / 1.22 / 1.71 | 1.54x |
| 4 | 23.4 | 4,279 | 0.83 / 1.53 / 2.16 | 2.36x |
| 8 | 18.3 | 5,466 | 1.24 / 2.87 / 5.74 | 3.02x |

A full day's 100,000 calls takes 18 s on 8 threads. Speedup flattens as threads share memory bandwidth.

## 7 Trade-offs & Bottlenecks at 10x Scale

A million calls a day is about 12 per second; one instance does thousands, so CPU is not the limit. The API holds
a whole upload in memory, so at 10x I would stream calls from a queue (Kafka/SQS), store reports in a database for
reviewers, and scale instances horizontally since calls are independent. The real bottleneck is accuracy:
paraphrases beat phrase lists, so the next step is a semantic second stage for calls the rules pass.

## 8 AI Assistance Audit Log

Tools: Claude (chat) as guide and reviewer, and for some edits; Claude Code in VS Code for most code; GitHub
Copilot once. I reviewed every change, ran the tests and made every commit myself.

Real AI bugs caught and fixed:

1. **Card leaks missed.** The generated digit finder joined "4111 1111 1111 1111, 12/27" into 20 digits, which
   failed Luhn, so the leak was not reported. Fixed the separators; added regression tests.
2. **CRITICAL request hidden.** "No, please tell me your OTP" counted as negated. The comma now ends a clause.
3. **Evaluation that graded itself.** It reported 1.000 because the policy was tuned on the bank it was scored on.
   Separate validation and test banks gave an honest 0.50, which led to the matching changes.
4. **Unrequested upgrade.** Copilot changed Java 21 to 25; reverted.
