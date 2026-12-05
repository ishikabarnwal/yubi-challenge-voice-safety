export default function EmptyState({ busy, onSample }) {
  return (
    <section className="empty">
      <h2>Check every call against the policy before it becomes a complaint.</h2>
      <p>
        Give VoiceGuard call transcripts as JSONL. Each call is checked against ten rules from RBI fair-practice and
        recovery guidelines and data-privacy basics, and gets a verdict with the exact words that broke a rule.
      </p>
      <button className="primary large" onClick={onSample} disabled={busy}>
        {busy ? 'Auditing…' : 'Audit the 16 sample calls'}
      </button>
    </section>
  )
}
