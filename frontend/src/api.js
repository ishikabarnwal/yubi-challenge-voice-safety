// Thin wrappers around the backend. Every error comes back as {"error", "status"} JSON.

async function request(path, options) {
  const response = await fetch(path, options)
  const isJson = (response.headers.get('content-type') || '').includes('application/json')
  const body = isJson ? await response.json() : await response.text()
  if (!response.ok) {
    const message = isJson && body.error ? body.error : `Request failed with status ${response.status}`
    throw new Error(message)
  }
  return body
}

export function fetchPolicy() {
  return request('/api/policy')
}

export function fetchSample() {
  return request('/api/sample')
}

export function auditJsonl(text) {
  return request('/api/audit', {
    method: 'POST',
    headers: { 'Content-Type': 'text/plain;charset=UTF-8' },
    body: text,
  })
}
