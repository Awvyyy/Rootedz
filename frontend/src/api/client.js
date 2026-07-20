const API_URL = import.meta.env.VITE_API_URL || '/api'

export class ApiError extends Error {
  constructor(message, status, fieldErrors = {}) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.fieldErrors = fieldErrors
  }
}

async function readResponse(response) {
  if (response.status === 204) return null

  const text = await response.text()
  if (!text) return null

  const contentType = response.headers.get('content-type') || ''
  if (contentType.includes('application/json')) {
    try {
      return JSON.parse(text)
    } catch {
      return null
    }
  }

  return text
}

export async function apiRequest(
  path,
  { method = 'GET', body, token, signal } = {},
) {
  const headers = { Accept: 'application/json' }

  if (body !== undefined) {
    headers['Content-Type'] = 'application/json'
  }

  if (token) {
    headers.Authorization = `Bearer ${token}`
  }

  let response
  try {
    response = await fetch(`${API_URL}${path}`, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body),
      signal,
    })
  } catch (error) {
    if (error.name === 'AbortError') throw error
    throw new ApiError(
      'Could not connect to Rootedz. Try again shortly.',
      0,
    )
  }

  const contentType = response.headers.get('content-type') || ''
  if (contentType.includes('text/html')) {
    throw new ApiError(
      'Rootedz received an invalid response. Reload the page and try again.',
      response.status,
    )
  }

  const data = await readResponse(response)

  if (!response.ok) {
    const message =
      (typeof data === 'object' && data?.message) ||
      (typeof data === 'string' && data) ||
      `Request failed (${response.status})`
    const fieldErrors =
      typeof data === 'object' && data?.fieldErrors ? data.fieldErrors : {}

    if (response.status === 401 && typeof window !== 'undefined') {
      window.dispatchEvent(new Event('rootedz:unauthorized'))
    }

    throw new ApiError(message, response.status, fieldErrors)
  }

  return data
}
