# Decisions

Each entry: what I chose, what I rejected, and why in one line.

## Approach

**Rules over an LLM classifier.** An auditor must be explainable, deterministic and cheap at 100,000 calls a day.
Rules give the same answer every time, point to exact words, cost nothing per call and are easy to change in
`policy.json`. The known weakness is unusual wordings (see "Results" below); a semantic second stage is future work.

**Fail-closed over fail-open.** In a safety system a missed violation is worse than an extra review. Broken lines are
QUARANTINE, crashing rules give REVIEW, and anything unaudited gets risk 100.

**Phrases and thresholds in `policy.json` over constants in code.** A compliance team can add a wording or change a
time window without a code change, and the loader validates the file at startup so a typo cannot silently disable a
rule.

## Matching

**Whole-word, case-insensitive phrases over raw substring search.** "pin" must not match "spinning", and transcripts
from speech-to-text often arrive in lower case.

**`*` endings and `...` gaps over a longer list of exact phrases.** The first version used exact phrases only. On
fresh wordings it scored F1 0.50 because "guarantees you 12 percent" did not match "guaranteed returns". Two small
pattern features fixed most of that without making the matcher hard to read.

**Negation only before the match (5 words, same clause) over full parsing.** It handles "we will never ask for your
OTP" and "nobody can promise guaranteed returns" with a few lines of code. Clauses end at punctuation and at
"but / then / toh / warna", so "No, please tell me your OTP" and "paisa nahi diya toh aadmi bhejenge" are still caught.

**Insults are never negated, threats can be.** "We will never visit your office" is not a threat, but "don't be an
idiot" is still abuse, so the two lists are separate.

**Hinglish cues after the item.** In Hindi word order the verb comes last ("OTP share kijiye"), so the sensitive-data
rule also looks for request verbs after the item.

**Checksums for numbers.** A 16-digit number is a card only if it passes Luhn; a 12-digit number is an Aadhaar only if it
starts with 2-9 and passes Verhoeff. This keeps ticket and reference numbers from being flagged. PAN has no checksum,
so it is a pattern match only.

**Digit runs stop at `/`, at "oh" that starts a run, and at `. ` or `, ` before a new number.** Otherwise a card number
followed by its expiry ("4111 ... 1111, 12/27") merges into one 20-digit number, fails Luhn and the leak is missed.

## Engine

**`ExecutorService` thread pool over reactive streams or Spring Batch.** One task per call and results collected in
submission order is enough for this load and easy to prove correct (parallel = sequential test).

**Immutable records for the data.** Nothing a thread reads can be changed by another thread, so no locks are needed.

**Plain-Java engine with Spring only at the edges.** The CLI, benchmark and tests run the same engine without starting
Spring, which keeps them fast and keeps the core easy to test.

**Calling hours in the call's own UTC offset.** RBI's 8 AM to 7 PM rule is about the customer's local time; the offset in
`start_time` is the best signal the transcript has. A timestamp without an offset is quarantined.

## Product

**One container that serves both API and UI.** One build, one image, one deploy, and the one-command run is just
`docker run`.

**PII masked in the UI, but exact in the report.** The report must keep exact evidence for the audit trail (it is as
sensitive as the transcript it came from), while the screen shows only the last 4 digits.

## Results and how they were measured

The policy was tuned on one template bank, then checked on a second bank it had never seen (validation). That check
scored F1 0.50, which led to the `*`/`...` matching. A third bank (test) was written and frozen before that change and
was evaluated once at the end:

| Policy version | Test-set precision | Recall | F1 |
|---|---:|---:|---:|
| 1.0 (exact phrases) | 0.416 | 0.632 | 0.502 |
| 1.1 (`*`, `...`, negation fixes) | 0.802 | 0.733 | 0.766 |

Limits: the same person wrote the rules and the test bank, so the test set is cleaner than real speech-to-text output.
Prompt-injection wordings (recall 0.13 on the test set) and unusual AI disclosures ("I'm a chatbot") are the weakest
areas.

## Future work (left out to keep the system simple)

- A semantic second stage (sentence embeddings or a small classifier) only for calls the rules pass, to catch
  paraphrases.
- Hinglish request verbs that come after a comma ("OTP aaya hoga, woh bata dijiye").
- Language-aware negation ("mat" is also an English word).
- Real-time streaming audit while the call is live, instead of after it ends.
- Persisting reports to a database and a reviewer workflow (assign, resolve, comment).
- Learning new phrases from reviewer feedback.
