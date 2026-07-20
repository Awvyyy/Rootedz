import { afterEach, describe, expect, it, vi } from 'vitest'

import { ApiError, apiRequest } from './client'

function createResponse({
  status = 200,
  ok = status >= 200 && status < 300,
  body = '',
  contentType = '',
} = {}) {
  return {
    status,
    ok,
    headers: {
      get: vi.fn((name) =>
        name.toLowerCase() === 'content-type' ? contentType : null,
      ),
    },
    text: vi.fn().mockResolvedValue(body),
  }
}

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('apiRequest success responses', () => {
  it('parses JSON and sends the requested body, token, and method', async () => {
    const response = createResponse({
      body: JSON.stringify({ id: 7, title: 'A branch' }),
      contentType: 'application/json; charset=utf-8',
    })
    const fetchMock = vi.fn().mockResolvedValue(response)
    vi.stubGlobal('fetch', fetchMock)

    await expect(
      apiRequest('/branches', {
        method: 'POST',
        body: { title: 'A branch' },
        token: 'jwt-token',
      }),
    ).resolves.toEqual({ id: 7, title: 'A branch' })

    expect(fetchMock).toHaveBeenCalledWith('/api/branches', {
      method: 'POST',
      headers: {
        Accept: 'application/json',
        'Content-Type': 'application/json',
        Authorization: 'Bearer jwt-token',
      },
      body: JSON.stringify({ title: 'A branch' }),
      signal: undefined,
    })
  })

  it('returns a plain-text response as text', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(
        createResponse({
          body: 'Email verified',
          contentType: 'text/plain; charset=utf-8',
        }),
      ),
    )

    await expect(apiRequest('/verify')).resolves.toBe('Email verified')
  })

  it.each([202, 204])('returns null for an empty %s response', async (status) => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(createResponse({ status })),
    )

    await expect(apiRequest('/operations/1')).resolves.toBeNull()
  })
})

describe('apiRequest failures', () => {
  it('rejects an HTML response instead of exposing it as API data', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(
        createResponse({
          body: '<html><body>Page is under construction</body></html>',
          contentType: 'text/html; charset=utf-8',
        }),
      ),
    )

    await expect(apiRequest('/root')).rejects.toMatchObject({
      name: 'ApiError',
      message:
        'Rootedz received an invalid response. Reload the page and try again.',
      status: 200,
    })
  })

  it('exposes the server message and validation field errors', async () => {
    const fieldErrors = {
      title: 'Title is required',
      description: 'Description is too long',
    }
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(
        createResponse({
          status: 400,
          body: JSON.stringify({
            message: 'Validation failed',
            fieldErrors,
          }),
          contentType: 'application/json',
        }),
      ),
    )

    const request = apiRequest('/roots', {
      method: 'POST',
      body: { title: '' },
    })

    await expect(request).rejects.toMatchObject({
      name: 'ApiError',
      message: 'Validation failed',
      status: 400,
      fieldErrors,
    })
    await expect(request).rejects.toBeInstanceOf(ApiError)
  })

  it('wraps a network failure in an ApiError with status 0', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')))

    const request = apiRequest('/roots')

    await expect(request).rejects.toMatchObject({
      name: 'ApiError',
      status: 0,
      fieldErrors: {},
    })
    await expect(request).rejects.toBeInstanceOf(ApiError)
  })
})
