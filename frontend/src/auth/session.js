const TOKEN_KEY = 'rootedz.access-token'
const LEGACY_TOKEN_KEY = 'rooted.access-token'

export function getStoredToken() {
  const token = sessionStorage.getItem(TOKEN_KEY)
  if (token) return token

  const legacyToken = sessionStorage.getItem(LEGACY_TOKEN_KEY)
  if (legacyToken) {
    sessionStorage.setItem(TOKEN_KEY, legacyToken)
    sessionStorage.removeItem(LEGACY_TOKEN_KEY)
  }
  return legacyToken
}

export function storeToken(token) {
  sessionStorage.setItem(TOKEN_KEY, token)
}

export function clearStoredToken() {
  sessionStorage.removeItem(TOKEN_KEY)
  sessionStorage.removeItem(LEGACY_TOKEN_KEY)
}

export function readTokenPayload(token) {
  if (!token) return null

  try {
    const payload = token.split('.')[1]
    if (!payload) return null
    const normalized = payload.replace(/-/g, '+').replace(/_/g, '/')
    const padded = normalized.padEnd(
      normalized.length + ((4 - (normalized.length % 4)) % 4),
      '=',
    )
    return JSON.parse(atob(padded))
  } catch {
    return null
  }
}

export function isTokenExpired(token, now = Date.now()) {
  const payload = readTokenPayload(token)
  if (!payload?.exp) return true
  return payload.exp * 1000 <= now + 30_000
}
