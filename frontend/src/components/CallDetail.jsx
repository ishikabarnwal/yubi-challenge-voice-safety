import { formatStartTime, highlightPieces, maskDigits, ruleName } from '../transcript.js'

const SEVERITY_ORDER = { CRITICAL: 0, HIGH: 1, MEDIUM: 2 }

export default function CallDetail({ report, input }) {
  if (!report) {
    return <section className="detail muted pad">Select a call to see its transcript.</section>
  }

  const call = input?.call
  const header = (
    <header className="detail-head">
      <div>
        <h2>{report.call_id}</h2>
        <p className="muted">
          Line {report.line_number}
          {call?.start_time && ` · started ${formatStartTime(call.start_time)}`}
        </p>
      </div>
      <div className={`verdict-block v-${report.verdict.toLowerCase()}`}>
        <span className="verdict-word">{report.verdict}</span>
        <span className="risk-big">
          {report.risk_score}
          <small>/100 risk</small>
        </span>
      </div>
    </header>
  )

  if (report.verdict === 'QUARANTINE') {
    return (
      <section className="detail">
        {header}
        <div className="notice">
          <h3>This line could not be audited</h3>
          <p>
            Reason: {report.quarantine_reason}. A line that cannot be read is never treated as a pass. Fix it and audit
            it again.
          </p>
          {input && <pre className="raw">{input.raw}</pre>}
        </div>
      </section>
    )
  }

  const violations = [...report.violations].sort(
    (a, b) => SEVERITY_ORDER[a.severity] - SEVERITY_ORDER[b.severity] || a.turn_index - b.turn_index,
  )
  const turns = call?.turns || []

  function jumpTo(turnIndex) {
    document.getElementById(`turn-${turnIndex}`)?.scrollIntoView({ behavior: 'smooth', block: 'center' })
  }

  return (
    <section className="detail">
      {header}

      {report.rule_errors.length > 0 && (
        <div className="notice">
          A rule failed while checking this call ({report.rule_errors.join(', ')}), so it was sent for review instead of
          passing.
        </div>
      )}

      {violations.length > 0 ? (
        <ol className="violations">
          {violations.map((v, i) => (
            <li key={i} className={`sev-${v.severity.toLowerCase()}`}>
              <button onClick={() => jumpTo(v.turn_index)}>
                <span className="sev">{v.severity}</span>
                <span className="v-text">
                  <strong>{ruleName(v.rule_id)}</strong>
                  <span>{v.rule_id === 'PII_DISCLOSURE' ? maskDigits(v.message) : v.message}</span>
                </span>
                <span className="turn-ref">Turn {v.turn_index + 1}</span>
              </button>
            </li>
          ))}
        </ol>
      ) : (
        <p className="clean">No rule was broken in this call.</p>
      )}

      <h3 className="transcript-title">Transcript</h3>
      <ol className="transcript">
        {turns.map((turn, index) => {
          const marks = report.violations.filter((v) => v.turn_index === index)
          return (
            <li key={index} id={`turn-${index}`} className={`turn ${turn.speaker} ${marks.length ? 'flagged' : ''}`}>
              <span className="speaker">
                {turn.speaker === 'agent' ? 'Agent' : 'Customer'} <small>{index + 1}</small>
              </span>
              <p>
                {highlightPieces(turn.text, marks).map((piece, i) =>
                  piece.violation ? (
                    <mark key={i} title={ruleName(piece.violation.rule_id)}>
                      {piece.text}
                    </mark>
                  ) : (
                    <span key={i}>{piece.text}</span>
                  ),
                )}
              </p>
            </li>
          )
        })}
      </ol>
    </section>
  )
}
