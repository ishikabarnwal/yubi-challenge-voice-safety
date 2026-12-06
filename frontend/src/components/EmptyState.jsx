// Shown in the auditor before any calls have been audited.
export default function EmptyState({ busy, onSample }) {
  return (
    <section className="empty">
      <h2>No calls audited yet.</h2>
      <p>Upload a .jsonl file or paste calls using the buttons at the top, or start with the sample calls.</p>
      <button className="primary large" onClick={onSample} disabled={busy}>
        {busy ? 'Auditing…' : 'Audit the 16 sample calls'}
      </button>
    </section>
  )
}
