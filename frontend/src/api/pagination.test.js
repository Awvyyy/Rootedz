import { beforeEach, describe, expect, it, vi } from 'vitest'

import { leavesApi } from './leaves'
import { rootsApi } from './roots'
import { apiRequest } from './client'

vi.mock('./client', () => ({
  apiRequest: vi.fn(),
}))

describe('public list pagination contracts', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('sends page and size when reading Roots', async () => {
    const signal = new AbortController().signal

    await rootsApi.list(3, 12, signal)

    expect(apiRequest).toHaveBeenCalledWith('/root?page=3&size=12', { signal })
  })

  it('sends page, size, and viewer token when reading Leaves', async () => {
    const signal = new AbortController().signal

    await leavesApi.list(7, 'jwt-token', 4, 25, signal)

    expect(apiRequest).toHaveBeenCalledWith(
      '/leaves/branch/7?page=4&size=25',
      { token: 'jwt-token', signal },
    )
  })
})
