import { cleanup, render, screen } from '@testing-library/react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { branchesApi } from '../api/branches'
import { leavesApi } from '../api/leaves'
import { AuthContext } from '../auth/context'
import { BranchPage } from '../pages/BranchPage'
import { BranchCard } from './BranchCard'

vi.mock('../api/branches', () => ({
  branchesApi: {
    get: vi.fn(),
    like: vi.fn(),
    unlike: vi.fn(),
    update: vi.fn(),
    remove: vi.fn(),
  },
}))

vi.mock('../api/leaves', () => ({
  leavesApi: {
    list: vi.fn(),
    create: vi.fn(),
  },
}))

const auth = {
  isAuthenticated: true,
  token: 'jwt-token',
  user: { id: 3, username: 'viewer', emailVerified: true },
}

const branch = {
  id: 7,
  title: 'Useful patterns',
  description: 'A practical discussion.',
  authorName: 'alice',
  rootTitle: 'Design',
  commentsCount: 2,
  rating: 4,
  likedByCurrentUser: false,
  tags: 'design,tools',
  containsPhoto: false,
  createdAt: '2026-07-15T12:00:00Z',
}

function renderWithProviders(element, initialEntry = '/') {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  })

  return render(
    <QueryClientProvider client={queryClient}>
      <AuthContext.Provider value={auth}>
        <MemoryRouter initialEntries={[initialEntry]}>{element}</MemoryRouter>
      </AuthContext.Provider>
    </QueryClientProvider>,
  )
}

describe('Branch like control placement', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  afterEach(() => {
    cleanup()
  })

  it('shows the like control on a Branch card', () => {
    renderWithProviders(<BranchCard branch={branch} />)

    expect(
      screen.getByRole('button', { name: /Like this Branch: Useful patterns/ }),
    ).toHaveAttribute('type', 'button')
  })

  it('shows the like control on the Branch detail page', async () => {
    branchesApi.get.mockResolvedValue(branch)
    leavesApi.list.mockResolvedValue({
      leaves: [],
      page: 0,
      size: 25,
      totalElements: 0,
      totalPages: 0,
      hasNext: false,
    })

    renderWithProviders(
      <Routes>
        <Route path="/b/:branchId" element={<BranchPage />} />
      </Routes>,
      '/b/7',
    )

    expect(
      await screen.findByRole('button', {
        name: /Like this Branch: Useful patterns/,
      }),
    ).toHaveAttribute('type', 'button')
    expect(branchesApi.get).toHaveBeenCalledWith('7', 'jwt-token', expect.anything())
  })
})
