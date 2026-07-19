import { cleanup, render, screen, waitFor, within } from '@testing-library/react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { usersApi } from '../api/users'
import { AuthContext } from '../auth/context'
import { ProfilePage } from './ProfilePage'

vi.mock('../api/users', () => ({
  usersApi: {
    get: vi.fn(),
  },
}))

function renderProfile() {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  })

  return render(
    <QueryClientProvider client={queryClient}>
      <AuthContext.Provider value={{ user: null }}>
        <MemoryRouter initialEntries={['/u/alice']}>
          <Routes>
            <Route path="/u/:username" element={<ProfilePage />} />
          </Routes>
        </MemoryRouter>
      </AuthContext.Provider>
    </QueryClientProvider>,
  )
}

function expectStat(label, value) {
  const stat = screen.getByText(label).parentElement
  expect(within(stat).getByText(String(value))).toBeInTheDocument()
}

describe('ProfilePage statistics', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  afterEach(() => {
    cleanup()
  })

  it('prefers the new helpful mark and comment response fields', async () => {
    usersApi.get.mockResolvedValue({
      username: 'alice',
      countryCode: 'UA',
      helpfulMarks: 12,
      commentsCount: 8,
      commends: 99,
      messages: 99,
    })

    renderProfile()
    await waitFor(() => expect(screen.getByRole('heading', { name: 'alice' })).toBeVisible())

    expectStat('helpful marks', 12)
    expectStat('comments', 8)
    expect(screen.queryByText('messages')).not.toBeInTheDocument()
  })

  it('keeps legacy profile response fields as fallbacks', async () => {
    usersApi.get.mockResolvedValue({
      username: 'alice',
      countryCode: 'UA',
      commends: 4,
      messages: 6,
    })

    renderProfile()
    await waitFor(() => expect(screen.getByRole('heading', { name: 'alice' })).toBeVisible())

    expectStat('helpful marks', 4)
    expectStat('comments', 6)
  })
})
