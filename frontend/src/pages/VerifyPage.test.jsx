import { cleanup, render, screen, waitFor } from '@testing-library/react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { BrowserRouter } from 'react-router-dom'
import { authApi } from '../api/auth'
import { VerifyPage } from './VerifyPage'

vi.mock('../api/auth', () => ({
  authApi: {
    verifyEmail: vi.fn(),
  },
}))

function renderVerifyPage() {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  })

  return render(
    <QueryClientProvider client={queryClient}>
      <BrowserRouter>
        <VerifyPage />
      </BrowserRouter>
    </QueryClientProvider>,
  )
}

describe('VerifyPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  afterEach(() => {
    cleanup()
    window.history.replaceState({}, '', '/')
  })

  it('uses the verification token once and removes it from the visible URL', async () => {
    authApi.verifyEmail.mockResolvedValue({ message: 'Email verified' })
    window.history.replaceState(
      {},
      '',
      '/verify?token=verification-secret&source=email#result',
    )

    renderVerifyPage()

    await waitFor(() =>
      expect(authApi.verifyEmail).toHaveBeenCalledWith(
        'verification-secret',
        expect.any(AbortSignal),
      ),
    )
    expect(await screen.findByRole('heading', { name: 'Email verified' })).toBeVisible()
    expect(window.location.pathname).toBe('/verify')
    expect(window.location.search).toBe('?source=email')
    expect(window.location.hash).toBe('#result')
    expect(window.location.href).not.toContain('verification-secret')
  })
})
