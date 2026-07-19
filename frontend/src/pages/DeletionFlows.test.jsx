import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { branchesApi } from '../api/branches'
import { leavesApi } from '../api/leaves'
import { rootsApi } from '../api/roots'
import { AuthContext } from '../auth/context'
import { LeafItem } from '../components/LeafItem'
import { BranchPage } from './BranchPage'
import { RootPage } from './RootPage'

vi.mock('../api/branches', () => ({
  branchesApi: {
    list: vi.fn(),
    get: vi.fn(),
    update: vi.fn(),
    remove: vi.fn(),
    like: vi.fn(),
    unlike: vi.fn(),
  },
}))

vi.mock('../api/leaves', () => ({
  leavesApi: {
    list: vi.fn(),
    create: vi.fn(),
    update: vi.fn(),
    remove: vi.fn(),
    like: vi.fn(),
    unlike: vi.fn(),
  },
}))

vi.mock('../api/roots', () => ({
  rootsApi: {
    get: vi.fn(),
    update: vi.fn(),
    remove: vi.fn(),
  },
}))

const auth = {
  isAuthenticated: true,
  token: 'jwt-token',
  user: {
    id: 1,
    username: 'alice',
    emailVerified: true,
  },
}

function emptyPage(itemsKey) {
  return {
    [itemsKey]: [],
    page: 0,
    size: 25,
    totalElements: 0,
    totalPages: 0,
    hasNext: false,
  }
}

function renderWithProviders(element, initialEntry = '/') {
  const queryClient = new QueryClient({
    defaultOptions: {
      queries: { retry: false },
      mutations: { retry: false },
    },
  })

  return render(
    <QueryClientProvider client={queryClient}>
      <AuthContext.Provider value={auth}>
        <MemoryRouter initialEntries={[initialEntry]}>{element}</MemoryRouter>
      </AuthContext.Provider>
    </QueryClientProvider>,
  )
}

async function confirmVisibleDialog() {
  const dialog = await screen.findByRole('dialog')
  fireEvent.click(within(dialog).getByRole('button', { name: 'Delete' }))
}

describe('content deletion flows', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  afterEach(() => {
    cleanup()
  })

  it('deletes an owned Leaf after confirmation', async () => {
    leavesApi.remove.mockResolvedValue({ message: 'Leaf deleted' })
    renderWithProviders(
      <LeafItem
        branchId="7"
        leaf={{
          id: 11,
          authorName: 'alice',
          commentary: 'A useful reply.',
          rating: 2,
          likedByCurrentUser: false,
          createdAt: '2026-07-15T12:00:00Z',
        }}
      />,
    )

    fireEvent.click(screen.getByRole('button', { name: 'Delete' }))
    await confirmVisibleDialog()

    await waitFor(() => {
      expect(leavesApi.remove).toHaveBeenCalledWith(11, 'jwt-token')
    })
  })

  it('deletes an owned empty Branch after confirmation', async () => {
    branchesApi.get.mockResolvedValue({
      id: 7,
      title: 'Useful patterns',
      description: 'A practical discussion.',
      authorName: 'alice',
      rootTitle: 'Design',
      commentsCount: 0,
      rating: 0,
      likedByCurrentUser: false,
      containsPhoto: false,
      createdAt: '2026-07-15T12:00:00Z',
    })
    branchesApi.remove.mockResolvedValue({ message: 'Branch deleted' })
    leavesApi.list.mockResolvedValue(emptyPage('leaves'))

    renderWithProviders(
      <Routes>
        <Route path="/b/:branchId" element={<BranchPage />} />
      </Routes>,
      '/b/7',
    )

    fireEvent.click(await screen.findByRole('button', { name: 'Delete' }))
    await confirmVisibleDialog()

    await waitFor(() => {
      expect(branchesApi.remove).toHaveBeenCalledWith(
        'Useful patterns',
        'jwt-token',
      )
    })
  })

  it('deletes an owned empty Root after confirmation', async () => {
    rootsApi.get.mockResolvedValue({
      id: 5,
      title: 'Design',
      description: 'A community for practical design.',
      authorUsername: 'alice',
      activityRating: 0,
      createdAt: '2026-07-15T12:00:00Z',
    })
    rootsApi.remove.mockResolvedValue({ message: 'Root deleted' })
    branchesApi.list.mockResolvedValue(emptyPage('branches'))

    renderWithProviders(
      <Routes>
        <Route path="/r/:rootTitle" element={<RootPage />} />
      </Routes>,
      '/r/Design',
    )

    fireEvent.click(await screen.findByRole('button', { name: 'Delete Root' }))
    await confirmVisibleDialog()

    await waitFor(() => {
      expect(rootsApi.remove).toHaveBeenCalledWith('Design', 'jwt-token')
    })
  })
})
