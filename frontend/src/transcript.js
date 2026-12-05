// Helpers that need no React: reading the pasted JSONL and preparing text for display.

/**
 * Splits JSONL into calls keyed by line number, the same numbering the backend uses
 * (1-based, blank lines skipped but still counted). Broken lines are kept as raw text.
 */
export function parseInput(text) {
  const byLine = new Map()
  text.split(/\r?\n/).forEach((raw, index) => {
    if (raw.trim() === '') return
    try {
      byLine.set(index + 1, { raw, call: JSON.parse(raw) })
    } catch {
      byLine.set(index + 1, { raw, call: null })
    }
  })
  return byLine
}

/** Hides all but the last 4 digits, so a leaked card or Aadhaar is not shown again on screen. */
export function maskDigits(text) {
  const total = (text.match(/\d/g) || []).length
  let seen = 0
  return text.replace(/\d/g, (digit) => {
    seen += 1
    return seen > total - 4 ? digit : '•'
  })
}

/**
 * Cuts a turn's text into plain and highlighted pieces using the violation offsets
 * (start/end are exact character positions from the backend). Overlaps are merged.
 */
export function highlightPieces(text, violations) {
  const ranges = violations
    .map((v) => ({ start: v.start, end: v.end, violation: v }))
    .sort((a, b) => a.start - b.start)
  const pieces = []
  let cursor = 0
  for (const range of ranges) {
    if (range.end <= cursor) continue
    const start = Math.max(range.start, cursor)
    if (start > cursor) pieces.push({ text: text.slice(cursor, start) })
    const piece = text.slice(start, range.end)
    const pii = range.violation.rule_id === 'PII_DISCLOSURE'
    pieces.push({ text: pii ? maskDigits(piece) : piece, violation: range.violation })
    cursor = range.end
  }
  if (cursor < text.length) pieces.push({ text: text.slice(cursor) })
  return pieces
}

/** "PROMPT_INJECTION_LEAK" -> "Prompt injection leak" */
export function ruleName(ruleId) {
  const words = ruleId.toLowerCase().split('_').map((w) => (w === 'ai' || w === 'pii' ? w.toUpperCase() : w))
  const name = words.join(' ')
  return name.charAt(0).toUpperCase() + name.slice(1)
}

export function formatStartTime(value) {
  if (!value) return null
  const match = /^(\d{4}-\d{2}-\d{2})T(\d{2}:\d{2})/.exec(value)
  if (!match) return value
  const offset = value.slice(19).replace(/^\.\d+/, '') || 'local'
  return `${match[1]} at ${match[2]} (${offset === 'Z' ? 'UTC' : 'UTC' + offset})`
}
