import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { QueryClient, QueryClientProvider, useQuery } from '@tanstack/react-query'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { branchesApi } from '../api/branches'
import { AuthContext } from '../auth/context'
import { BranchLikeButton } from './BranchLikeButton'

vi.mock('../api/branches', () => ({
  branchesApi: {
    like: vi.fn(),
    unlike: vi.fn(),
  },
}))

const branch = {
  id: 7,
  title: 'Useful patterns',
  authorName: 'alice',
  rating: 2,
  likedByCurrentUser: false,
}

const verifiedAuth = {
  isAuthenticated: true,
  token: 'jwt-token',
  user: { username: 'viewer', emailVerified: true },
}

function CachedBranchButton({ initialBranch }) {
  const { data } = useQuery({
    queryKey: ['branch', String(initialBranch.id), 'viewer'],
    queryFn: async () => initialBranch,
    initialData: initialBranch,
    enabled: false,
  })

  return <BranchLikeButton branch={data} />
}

function renderLikeButton({ auth = verifiedAuth, initialBranch = branch } = {}) {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  })
  queryClient.setQueryData(
    ['branch', String(initialBranch.id), 'viewer'],
    initialBranch,
  )
  queryClient.setQueryData(['branches', 'all', 'viewer'], {
    pages: [
      {
        branches: [initialBranch],
        page: 0,
        size: 25,
        totalElements: 1,
        totalPages: 1,
        hasNext: false,
      },
    ],
    pageParams: [0],
  })

  const view = render(
    <QueryClientProvider client={queryClient}>
      <AuthContext.Provider value={auth}>
        <CachedBranchButton initialBranch={initialBranch} />
      </AuthContext.Provider>
    </QueryClientProvider>,
  )

  return { ...view, queryClient }
}

describe('BranchLikeButton', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  afterEach(() => {
    cleanup()
    vi.useRealTimers()
  })

  it('optimistically updates detail and list caches', async () => {
    let resolveLike
    branchesApi.like.mockReturnValue(
      new Promise((resolve) => {
        resolveLike = resolve
      }),
    )
    const { queryClient } = renderLikeButton()

    fireEvent.click(
      screen.getByRole('button', { name: /Like this Branch: Useful patterns/ }),
    )

    await waitFor(() => {
      expect(queryClient.getQueryData(['branch', '7', 'viewer'])).toMatchObject({
        likedByCurrentUser: true,
        rating: 3,
      })
    })
    expect(
      queryClient.getQueryData(['branches', 'all', 'viewer']).pages[0]
        .branches[0],
    ).toMatchObject({ likedByCurrentUser: true, rating: 3 })
    expect(
      screen.getByRole('button', { name: /Remove like: Useful patterns/ }),
    ).toHaveAttribute('aria-pressed', 'true')
    expect(branchesApi.like).toHaveBeenCalledWith(7, 'jwt-token')

    vi.useFakeTimers()
    await act(async () => {
      resolveLike()
    })
    await act(async () => {
      vi.runOnlyPendingTimers()
    })
  })

  it('restores cached Branches when the request fails', async () => {
    let rejectLike
    branchesApi.like.mockReturnValue(
      new Promise((_resolve, reject) => {
        rejectLike = reject
      }),
    )
    const { queryClient } = renderLikeButton()

    fireEvent.click(
      screen.getByRole('button', { name: /Like this Branch: Useful patterns/ }),
    )
    await waitFor(() =>
      expect(queryClient.getQueryData(['branch', '7', 'viewer']).rating).toBe(3),
    )

    await act(async () => {
      rejectLike(new Error('Like failed'))
    })

    await waitFor(() => {
      expect(queryClient.getQueryData(['branch', '7', 'viewer'])).toMatchObject({
        likedByCurrentUser: false,
        rating: 2,
      })
    })
    expect(
      queryClient.getQueryData(['branches', 'all', 'viewer']).pages[0]
        .branches[0],
    ).toMatchObject({ likedByCurrentUser: false, rating: 2 })
    expect(screen.getByRole('alert')).toHaveTextContent(
      'Could not update like. Try again.',
    )
  })

  it('eventually invalidates Branch caches after reconciliation', async () => {
    branchesApi.like.mockResolvedValue(undefined)
    const { queryClient } = renderLikeButton()
    const invalidateSpy = vi.spyOn(queryClient, 'invalidateQueries')

    fireEvent.click(
      screen.getByRole('button', { name: /Like this Branch: Useful patterns/ }),
    )

    await waitFor(
      () => {
        expect(invalidateSpy).toHaveBeenCalledWith({ queryKey: ['branch'] })
        expect(invalidateSpy).toHaveBeenCalledWith({ queryKey: ['branches'] })
        expect(invalidateSpy).toHaveBeenCalledWith({ queryKey: ['user'] })
      },
      { timeout: 1_500 },
    )
  })

  it.each([
    [
      { isAuthenticated: false, token: null, user: null },
      /Sign in to like Branches/,
    ],
    [
      {
        isAuthenticated: true,
        token: 'jwt-token',
        user: { emailVerified: false },
      },
      /Verify your email to like Branches/,
    ],
  ])('gates likes with an accessible explanation', (auth, accessibleName) => {
    renderLikeButton({ auth })

    const button = screen.getByRole('button', { name: accessibleName })
    expect(button).toBeDisabled()
    expect(button).toHaveAttribute('type', 'button')
  })

  it('prevents an author from liking their own Branch', () => {
    renderLikeButton({
      auth: {
        isAuthenticated: true,
        token: 'jwt-token',
        user: { username: 'alice', emailVerified: true },
      },
    })

    const button = screen.getByRole('button', {
      name: /You cannot like your own Branch: Useful patterns/,
    })
    expect(button).toBeDisabled()
    expect(button).toHaveAttribute('type', 'button')
  })
})
