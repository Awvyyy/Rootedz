import { beforeEach, describe, expect, it, vi } from 'vitest'

import { authApi } from './auth'
import { apiRequest } from './client'

vi.mock('./client', () => ({
  apiRequest: vi.fn(),
}))

describe('authApi request contracts', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('logs in with a username and password', async () => {
    await authApi.login({
      username: 'alice',
      password: 'password123',
      email: 'ignored@example.com',
    })

    expect(apiRequest).toHaveBeenCalledWith('/auth/login', {
      method: 'POST',
      body: { username: 'alice', password: 'password123' },
      signal: undefined,
    })
  })

  it('registers without a country code', async () => {
    await authApi.register({
      username: 'alice',
      email: 'alice@example.com',
      password: 'password123',
      countryCode: 'UA',
    })

    expect(apiRequest).toHaveBeenCalledWith('/auth/register', {
      method: 'POST',
      body: {
        username: 'alice',
        email: 'alice@example.com',
        password: 'password123',
      },
      signal: undefined,
    })
  })
})
