import { ruleName } from '../transcript.js'

export default function PolicyPanel({ policy, onClose }) {
  return (
    <section className="policy-panel" aria-label="Policy rules">
      <div className="policy-head">
        <h2>Rules in policy {policy ? `v${policy.policy_version}` : ''}</h2>
        <button className="link-button" onClick={onClose}>
          Close
        </button>
      </div>
      {!policy ? (
        <p className="muted">The policy could not be loaded. Check that the server is running.</p>
      ) : (
        <table>
          <thead>
            <tr>
              <th>Rule</th>
              <th>Severity</th>
              <th>Status</th>
            </tr>
          </thead>
          <tbody>
            {policy.rules.map((r) => (
              <tr key={r.rule_id}>
                <td>{ruleName(r.rule_id)}</td>
                <td>
                  <span className={`sev-pill sev-${r.severity.toLowerCase()}`}>{r.severity}</span>
                </td>
                <td>{r.enabled ? 'On' : 'Off'}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      <p className="muted small">
        Any critical or high violation fails a call, medium-only goes to review, and a line that cannot be read is
        quarantined. Phrases and thresholds live in policy.json.
      </p>
    </section>
  )
}
