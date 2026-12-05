// Calls sorted by risk, worst first, so a reviewer starts with what matters most.
export default function CallList({ reports, selectedLine, onSelect }) {
  return (
    <nav className="call-list" aria-label="Calls">
      {reports.length === 0 && <p className="muted pad">No calls with this verdict.</p>}
      <ul>
        {reports.map((r) => (
          <li key={r.line_number}>
            <button
              className={r.line_number === selectedLine ? 'call-row selected' : 'call-row'}
              onClick={() => onSelect(r.line_number)}
              aria-current={r.line_number === selectedLine}
            >
              <span className={`verdict-tag v-${r.verdict.toLowerCase()}`}>{r.verdict}</span>
              <span className="call-id">{r.call_id}</span>
              <span className="risk" title="Risk score (0-100)">
                {r.risk_score}
              </span>
              <span className="call-meta">
                {r.verdict === 'QUARANTINE'
                  ? 'Not audited'
                  : r.violations.length === 0
                    ? 'No violations'
                    : `${r.violations.length} violation${r.violations.length > 1 ? 's' : ''}`}
                {r.rule_errors.length > 0 && ' · rule error'}
              </span>
            </button>
          </li>
        ))}
      </ul>
    </nav>
  )
}
