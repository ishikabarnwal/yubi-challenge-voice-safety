import { useEffect, useMemo, useState } from 'react'
import { auditJsonl, fetchPolicy, fetchSample } from './api.js'
import { parseInput } from './transcript.js'
import InputBar from './components/InputBar.jsx'
import Summary from './components/Summary.jsx'
import CallList from './components/CallList.jsx'
import CallDetail from './components/CallDetail.jsx'
import PolicyPanel from './components/PolicyPanel.jsx'
import EmptyState from './components/EmptyState.jsx'
import Landing from './components/Landing.jsx'

const VERDICT_ORDER = { FAIL: 0, REVIEW: 1, QUARANTINE: 2, PASS: 3 }

export default function App() {
  const [policy, setPolicy] = useState(null)
  const [result, setResult] = useState(null) // { summary, reports, inputs }
  const [selectedLine, setSelectedLine] = useState(null)
  const [verdictFilter, setVerdictFilter] = useState('ALL')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState(null)
  const [showPolicy, setShowPolicy] = useState(false)
  const [view, setView] = useState('home') // 'home' or 'audit'

  useEffect(() => {
    fetchPolicy().then(setPolicy).catch(() => setPolicy(null))
  }, [])

  async function runAudit(text) {
    setBusy(true)
    setError(null)
    try {
      const response = await auditJsonl(text)
      setResult({ ...response, inputs: parseInput(text) })
      setView('audit')
      setVerdictFilter('ALL')
      const worst = [...response.reports].sort(
        (a, b) => VERDICT_ORDER[a.verdict] - VERDICT_ORDER[b.verdict] || b.risk_score - a.risk_score,
      )[0]
      setSelectedLine(worst ? worst.line_number : null)
    } catch (e) {
      setError(e.message)
    } finally {
      setBusy(false)
    }
  }

  async function runSample() {
    setBusy(true)
    setError(null)
    try {
      const text = await fetchSample()
      await runAudit(text)
    } catch (e) {
      setError(e.message)
      setBusy(false)
    }
  }

  const visibleReports = useMemo(() => {
    if (!result) return []
    const reports = verdictFilter === 'ALL' ? result.reports : result.reports.filter((r) => r.verdict === verdictFilter)
    // Worst first: failed calls by risk, then review, then quarantined lines, then passes.
    return [...reports].sort(
      (a, b) =>
        VERDICT_ORDER[a.verdict] - VERDICT_ORDER[b.verdict] ||
        b.risk_score - a.risk_score ||
        a.line_number - b.line_number,
    )
  }, [result, verdictFilter])

  const selected = result?.reports.find((r) => r.line_number === selectedLine) || null

  function downloadReports() {
    const lines = result.reports.map((r) => JSON.stringify(r)).join('\n') + '\n'
    const url = URL.createObjectURL(new Blob([lines], { type: 'application/x-ndjson' }))
    const link = document.createElement('a')
    link.href = url
    link.download = 'reports.jsonl'
    link.click()
    URL.revokeObjectURL(url)
  }

  function goHome() {
    setResult(null)
    setError(null)
    setView('home')
    window.scrollTo(0, 0)
  }

  if (view === 'home' && !result) {
    return (
      <>
        {error && (
          <div className="error floating" role="alert">
            {error}
          </div>
        )}
        <Landing busy={busy} policy={policy} onSample={runSample} onAudit={runAudit} onOpen={() => setView('audit')} />
      </>
    )
  }

  return (
    <div className="app">
      <header className="topbar">
        <button className="brand" onClick={goHome} title="Back to the home page">
          <img src="/favicon.svg" alt="" width="28" height="28" />
          <div>
            <h1>VoiceGuard</h1>
            <p>Safety and compliance audit for AI voice agent calls</p>
          </div>
        </button>
        <InputBar busy={busy} onSample={runSample} onAudit={runAudit} />
        <button className="link-button" onClick={() => setShowPolicy((v) => !v)} aria-expanded={showPolicy}>
          {policy ? `Policy v${policy.policy_version}` : 'Policy'}
        </button>
      </header>

      {showPolicy && <PolicyPanel policy={policy} onClose={() => setShowPolicy(false)} />}

      {error && (
        <div className="error" role="alert">
          {error}
        </div>
      )}

      {!result ? (
        <EmptyState busy={busy} onSample={runSample} />
      ) : (
        <>
          <Summary
            summary={result.summary}
            filter={verdictFilter}
            onFilter={setVerdictFilter}
            onDownload={downloadReports}
          />
          <main className="workspace">
            <CallList reports={visibleReports} selectedLine={selectedLine} onSelect={setSelectedLine} />
            <CallDetail report={selected} input={selected ? result.inputs.get(selected.line_number) : null} />
          </main>
        </>
      )}
    </div>
  )
}
