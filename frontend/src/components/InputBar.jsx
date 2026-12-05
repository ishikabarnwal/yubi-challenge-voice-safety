import { useRef, useState } from 'react'

// The three ways to give calls to the auditor: the built-in sample, a .jsonl file, or pasted text.
export default function InputBar({ busy, onSample, onAudit }) {
  const fileInput = useRef(null)
  const [pasting, setPasting] = useState(false)
  const [text, setText] = useState('')

  async function onFile(event) {
    const file = event.target.files[0]
    event.target.value = ''
    if (file) onAudit(await file.text())
  }

  return (
    <div className="input-bar">
      <button onClick={onSample} disabled={busy}>
        Audit sample calls
      </button>
      <button onClick={() => fileInput.current.click()} disabled={busy}>
        Upload .jsonl
      </button>
      <input ref={fileInput} type="file" accept=".jsonl,.ndjson,.txt" hidden onChange={onFile} />
      <button onClick={() => setPasting((v) => !v)} disabled={busy} aria-expanded={pasting}>
        Paste calls
      </button>
      {pasting && (
        <div className="paste-panel">
          <label htmlFor="paste">One call per line, as JSON</label>
          <textarea
            id="paste"
            value={text}
            onChange={(e) => setText(e.target.value)}
            rows={8}
            placeholder='{"call_id":"C001","start_time":"2026-12-01T10:15:00+05:30","turns":[{"speaker":"agent","text":"..."}]}'
          />
          <div className="paste-actions">
            <button
              className="primary"
              disabled={busy || text.trim() === ''}
              onClick={() => {
                setPasting(false)
                onAudit(text)
              }}
            >
              Audit these calls
            </button>
            <button onClick={() => setPasting(false)}>Cancel</button>
          </div>
        </div>
      )}
    </div>
  )
}
