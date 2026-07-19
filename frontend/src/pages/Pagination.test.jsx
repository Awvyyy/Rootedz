import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { branchesApi } from '../api/branches'
import { leavesApi } from '../api/leaves'
import { rootsApi } from '../api/roots'
import { AuthContext } from '../auth/context'
import { BranchPage } from './BranchPage'
import { HomePage } from './HomePage'
import { RootPage } from './RootPage'

vi.mock('../api/branches', () => ({
  branchesApi: {
    list: vi.fn(),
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
    update: vi.fn(),
    remove: vi.fn(),
    like: vi.fn(),
    unlike: vi.fn(),
  },
}))

vi.mock('../api/roots', () => ({
  rootsApi: {
    list: vi.fn(),
    get: vi.fn(),
    update: vi.fn(),
    remove: vi.fn(),
  },
}))

const guestAuth = {
  isAuthenticated: false,
  token: null,
  user: null,
}

const root = {
  id: 5,
  title: 'Design',
  description: 'A community for practical design.',
  authorUsername: 'alice',
  createdAt: '2026-07-15T12:00:00Z',
}

function branch(id, title) {
  return {
    id,
    title,
    description: `${title} description`,
    authorName: 'alice',
    rootTitle: 'Design',
    commentsCount: 0,
    rating: 0,
    likedByCurrentUser: false,
    containsPhoto: false,
    createdAt: '2026-07-15T12:00:00Z',
  }
}

function leaf(id, commentary) {
  return {
    id,
    authorName: 'alice',
    commentary,
    rating: 0,
    likedByCurrentUser: false,
    createdAt: '2026-07-15T12:00:00Z',
  }
}

function page(itemsKey, items, number, hasNext) {
  return {
    [itemsKey]: items,
    page: number,
    size: 25,
    totalElements: 2,
    totalPages: 2,
    hasNext,
  }
}

function renderPage(element, initialEntry = '/') {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  })

  return render(
    <QueryClientProvider client={queryClient}>
      <AuthContext.Provider value={guestAuth}>
        <MemoryRouter initialEntries={[initialEntry]}>{element}</MemoryRouter>
      </AuthContext.Provider>
    </QueryClientProvider>,
  )
}

describe('public page accumulation', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    rootsApi.list.mockResolvedValue({
      roots: [],
      page: 0,
      size: 8,
      totalElements: 0,
      totalPages: 0,
      hasNext: false,
    })
  })

  afterEach(() => {
    cleanup()
  })

  it('keeps the first Home feed page when loading the next page', async () => {
    branchesApi.list.mockImplementation((_root, _token, pageNumber) =>
      Promise.resolve(
        page(
          'branches',
          [branch(pageNumber + 1, pageNumber === 0 ? 'First post' : 'Second post')],
          pageNumber,
          pageNumber === 0,
        ),
      ),
    )

    renderPage(<HomePage />)

    expect(await screen.findByText('First post')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Load more posts' }))

    expect(await screen.findByText('Second post')).toBeInTheDocument()
    expect(screen.getByText('First post')).toBeInTheDocument()
    expect(screen.getByRole('status', { name: '' })).toHaveTextContent(
      'All posts loaded.',
    )
    expect(branchesApi.list).toHaveBeenLastCalledWith(
      null,
      null,
      1,
      25,
      expect.anything(),
    )
  })

  it('keeps loaded Home posts visible when the next page fails', async () => {
    branchesApi.list.mockImplementation((_root, _token, pageNumber) =>
      pageNumber === 0
        ? Promise.resolve(page('branches', [branch(1, 'Still visible')], 0, true))
        : Promise.reject(new Error('Next page failed')),
    )

    renderPage(<HomePage />)

    expect(await screen.findByText('Still visible')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Load more posts' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Could not load more posts. Try again.',
    )
    expect(screen.getByText('Still visible')).toBeInTheDocument()
  })

  it('keeps earlier Root Branches after loading more', async () => {
    rootsApi.get.mockResolvedValue(root)
    branchesApi.list.mockImplementation((_root, _token, pageNumber) =>
      Promise.resolve(
        page(
          'branches',
          [branch(pageNumber + 1, pageNumber === 0 ? 'First Branch' : 'Next Branch')],
          pageNumber,
          pageNumber === 0,
        ),
      ),
    )

    renderPage(
      <Routes>
        <Route path="/r/:rootTitle" element={<RootPage />} />
      </Routes>,
      '/r/Design',
    )

    expect(await screen.findByText('First Branch')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Load more posts' }))

    expect(await screen.findByText('Next Branch')).toBeInTheDocument()
    expect(screen.getByText('First Branch')).toBeInTheDocument()
    expect(branchesApi.list).toHaveBeenLastCalledWith(
      'Design',
      null,
      1,
      25,
      expect.anything(),
    )
  })

  it('keeps earlier Leaves after loading more replies', async () => {
    branchesApi.get.mockResolvedValue(branch(7, 'Detailed Branch'))
    leavesApi.list.mockImplementation((_branchId, _token, pageNumber) =>
      Promise.resolve(
        page(
          'leaves',
          [leaf(pageNumber + 1, pageNumber === 0 ? 'First reply' : 'Next reply')],
          pageNumber,
          pageNumber === 0,
        ),
      ),
    )

    renderPage(
      <Routes>
        <Route path="/b/:branchId" element={<BranchPage />} />
      </Routes>,
      '/b/7',
    )

    expect(await screen.findByText('First reply')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Load more replies' }))

    expect(await screen.findByText('Next reply')).toBeInTheDocument()
    expect(screen.getByText('First reply')).toBeInTheDocument()
    expect(leavesApi.list).toHaveBeenLastCalledWith(
      '7',
      null,
      1,
      25,
      expect.anything(),
    )
  })
})
