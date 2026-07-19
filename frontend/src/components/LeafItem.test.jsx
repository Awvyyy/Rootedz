import { cleanup, render, screen } from '@testing-library/react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { afterEach, describe, expect, it } from 'vitest'
import { MemoryRouter } from 'react-router-dom'
import { AuthContext } from '../auth/context'
import { LeafItem } from './LeafItem'

afterEach(() => {
  cleanup()
})

describe('LeafItem helpful mark gating', () => {
  it('prevents an author from marking their own Leaf as helpful', () => {
    const queryClient = new QueryClient({
      defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
    })
    const leaf = {
      id: 11,
      authorName: 'alice',
      commentary: 'A useful reply.',
      rating: 3,
      likedByCurrentUser: false,
      createdAt: '2026-07-15T12:00:00Z',
    }
    const auth = {
      isAuthenticated: true,
      token: 'jwt-token',
      user: { username: 'alice', emailVerified: true },
    }

    render(
      <QueryClientProvider client={queryClient}>
        <AuthContext.Provider value={auth}>
          <MemoryRouter>
            <LeafItem leaf={leaf} branchId="7" />
          </MemoryRouter>
        </AuthContext.Provider>
      </QueryClientProvider>,
    )

    const button = screen.getByRole('button', {
      name: /You cannot mark your own Leaf as helpful/,
    })
    expect(button).toBeDisabled()
    expect(button).toHaveAttribute('type', 'button')
  })
})
