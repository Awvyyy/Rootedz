import { beforeEach, describe, expect, it } from 'vitest'

import {
  clearStoredToken,
  getStoredToken,
  isTokenExpired,
  readTokenPayload,
  storeToken,
} from './session'

function createToken(payload) {
  const encodedPayload = btoa(JSON.stringify(payload))
    .replace(/\+/g, '-')
    .replace(/\//g, '_')
    .replace(/=+$/, '')

  return `header.${encodedPayload}.signature`
}

describe('session token storage', () => {
  beforeEach(() => {
    sessionStorage.clear()
  })

  it('stores, reads, and clears the access token in sessionStorage', () => {
    expect(getStoredToken()).toBeNull()

    storeToken('access-token')

    expect(getStoredToken()).toBe('access-token')
    expect(sessionStorage.getItem('rootedz.access-token')).toBe('access-token')

    clearStoredToken()

    expect(getStoredToken()).toBeNull()
  })

  it('migrates a token saved under the previous product key', () => {
    sessionStorage.setItem('rooted.access-token', 'legacy-token')

    expect(getStoredToken()).toBe('legacy-token')
    expect(sessionStorage.getItem('rootedz.access-token')).toBe('legacy-token')
    expect(sessionStorage.getItem('rooted.access-token')).toBeNull()
  })
})

describe('readTokenPayload', () => {
  it('decodes a JWT payload encoded with Base64URL', () => {
    const payload = {
      sub: 'alice',
      roles: ['USER'],
      exp: 1_900_000_000,
      marker: '">',
    }

    expect(readTokenPayload(createToken(payload))).toEqual(payload)
  })

  it.each([undefined, '', 'not-a-jwt', 'header.%%%.signature'])(
    'returns null for an absent or malformed token: %s',
    (token) => {
      expect(readTokenPayload(token)).toBeNull()
    },
  )
})

describe('isTokenExpired', () => {
  const now = 1_800_000_000_000

  it('keeps a token valid when it expires outside the 30-second safety window', () => {
    const token = createToken({ exp: now / 1000 + 31 })

    expect(isTokenExpired(token, now)).toBe(false)
  })

  it('treats a token as expired inside the 30-second safety window', () => {
    const token = createToken({ exp: now / 1000 + 30 })

    expect(isTokenExpired(token, now)).toBe(true)
  })

  it('treats malformed tokens and tokens without exp as expired', () => {
    expect(isTokenExpired('malformed', now)).toBe(true)
    expect(isTokenExpired(createToken({ sub: 'alice' }), now)).toBe(true)
  })
})
