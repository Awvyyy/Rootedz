import { beforeEach, describe, expect, it, vi } from 'vitest'

import { branchesApi } from './branches'
import { apiRequest } from './client'

vi.mock('./client', () => ({
  apiRequest: vi.fn(),
}))

describe('branchesApi social contracts', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('includes the viewer token when reading Branches', async () => {
    const signal = new AbortController().signal

    await branchesApi.list('Design', 'jwt-token', 2, 40, signal)
    await branchesApi.get(7, 'jwt-token', signal)

    expect(apiRequest).toHaveBeenNthCalledWith(
      1,
      '/branch?rootTitle=Design&page=2&size=40',
      {
        token: 'jwt-token',
        signal,
      },
    )
    expect(apiRequest).toHaveBeenNthCalledWith(2, '/branch/7', {
      token: 'jwt-token',
      signal,
    })
  })

  it('likes and unlikes a Branch through the same resource endpoint', async () => {
    await branchesApi.like(7, 'jwt-token')
    await branchesApi.unlike(7, 'jwt-token')

    expect(apiRequest).toHaveBeenNthCalledWith(1, '/branch/7/like', {
      method: 'POST',
      token: 'jwt-token',
    })
    expect(apiRequest).toHaveBeenNthCalledWith(2, '/branch/7/like', {
      method: 'DELETE',
      token: 'jwt-token',
    })
  })
})
