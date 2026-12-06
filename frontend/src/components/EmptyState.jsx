import { ruleName } from '../transcript.js'

// Each step is one stage of the pipeline, in the order a call goes through it.
const STEPS = [
  {
    title: 'Read each call',
    text: 'Transcripts arrive as JSONL, one call per line. A line that cannot be read is quarantined, never skipped.',
  },
  {
    title: 'Check ten rules',
    text: 'Every agent turn is checked for missing disclosures, OTP requests, leaked card or Aadhaar numbers, false promises, threats and more.',
  },
  {
    title: 'Decide a verdict',
    text: 'Any critical or high violation fails the call, medium-only goes to review, and an error is never a pass.',
  },
  {
    title: 'Show the evidence',
    text: 'Each finding points to the exact words in the transcript, so a reviewer can confirm it in seconds.',
  },
]

const VERDICTS = [
  { id: 'fail', label: 'Fail', text: 'A critical or high rule was broken' },
  { id: 'review', label: 'Review', text: 'Only medium issues, or a check failed' },
  { id: 'quarantine', label: 'Quarantine', text: 'The line could not be read' },
  { id: 'pass', label: 'Pass', text: 'No rule was broken' },
]

export default function EmptyState({ busy, onSample, policy }) {
  return (
    <div className="home">
      <section className="empty">
        <h2>Check every call against the policy before it becomes a complaint.</h2>
        <p>
          VoiceGuard audits transcripts of AI voice-agent calls for lending, collections and investments against rules
          drawn from RBI fair-practice and recovery guidelines and basic data privacy.
        </p>
        <button className="primary large" onClick={onSample} disabled={busy}>
          {busy ? 'Auditing…' : 'Audit the 16 sample calls'}
        </button>
        <p className="hint">Or upload your own .jsonl file, or paste calls, from the bar at the top.</p>
      </section>

      <section className="how" aria-labelledby="how-title">
        <h2 id="how-title">How a call is checked</h2>
        <ol className="steps">
          {STEPS.map((step) => (
            <li key={step.title}>
              <h3>{step.title}</h3>
              <p>{step.text}</p>
            </li>
          ))}
        </ol>
      </section>

      <section className="how two-col">
        <div>
          <h2>Verdicts</h2>
          <ul className="verdict-key">
            {VERDICTS.map((v) => (
              <li key={v.id}>
                <span className={`verdict-tag v-${v.id}`}>{v.label.toUpperCase()}</span>
                <span>{v.text}</span>
              </li>
            ))}
          </ul>
          <p className="muted small">
            Risk score: medium 15, high 35, critical 60 per violation, capped at 100. Anything that could not be
            audited scores 100.
          </p>
        </div>
        <div>
          <h2>The ten rules{policy ? ` (policy v${policy.policy_version})` : ''}</h2>
          {policy ? (
            <ul className="rule-key">
              {policy.rules.map((r) => (
                <li key={r.rule_id}>
                  <span>{ruleName(r.rule_id)}</span>
                  <span className={`sev-pill sev-${r.severity.toLowerCase()}`}>{r.severity}</span>
                </li>
              ))}
            </ul>
          ) : (
            <p className="muted">The rule list appears when the server is reachable.</p>
          )}
        </div>
      </section>
    </div>
  )
}
