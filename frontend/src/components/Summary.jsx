import { ruleName } from '../transcript.js'

const VERDICTS = ['FAIL', 'REVIEW', 'QUARANTINE', 'PASS']

// One bar shows how the batch splits by verdict; clicking a verdict filters the call list.
export default function Summary({ summary, filter, onFilter, onDownload }) {
  const total = summary.total_calls
  const rules = Object.entries(summary.violations_by_rule).filter(([, count]) => count > 0)
  const maxRule = Math.max(1, ...rules.map(([, count]) => count))

  return (
    <section className="summary" aria-label="Audit summary">
      <div className="verdicts">
        <p className="headline">
          <strong>{summary.verdict_counts.FAIL}</strong> of {total} calls failed the policy
          {summary.verdict_counts.REVIEW > 0 && <>, {summary.verdict_counts.REVIEW} need review</>}
          {summary.verdict_counts.QUARANTINE > 0 && <>, {summary.verdict_counts.QUARANTINE} could not be read</>}.
        </p>
        <div className="verdict-bar" role="img" aria-label="Calls by verdict">
          {VERDICTS.map((v) =>
            summary.verdict_counts[v] > 0 ? (
              <span
                key={v}
                className={`segment v-${v.toLowerCase()}`}
                style={{ flexGrow: summary.verdict_counts[v] }}
              />
            ) : null,
          )}
        </div>
        <div className="verdict-filters">
          <button className={filter === 'ALL' ? 'chip active' : 'chip'} onClick={() => onFilter('ALL')}>
            All <strong>{total}</strong>
          </button>
          {VERDICTS.map((v) => (
            <button
              key={v}
              className={filter === v ? `chip active v-${v.toLowerCase()}` : `chip v-${v.toLowerCase()}`}
              onClick={() => onFilter(v)}
              disabled={summary.verdict_counts[v] === 0}
            >
              <span className="dot" />
              {v.charAt(0) + v.slice(1).toLowerCase()} <strong>{summary.verdict_counts[v]}</strong>
            </button>
          ))}
        </div>
      </div>

      <div className="rule-counts">
        <h2>Violations by rule</h2>
        {rules.length === 0 ? (
          <p className="muted">No violations in this batch.</p>
        ) : (
          <ul>
            {rules.map(([id, count]) => (
              <li key={id}>
                <span className="rule-label">{ruleName(id)}</span>
                <span className="rule-bar" style={{ width: `${(count / maxRule) * 100}%` }} />
                <span className="rule-count">{count}</span>
              </li>
            ))}
          </ul>
        )}
        <button className="link-button" onClick={onDownload}>
          Download reports (.jsonl)
        </button>
      </div>
    </section>
  )
}
