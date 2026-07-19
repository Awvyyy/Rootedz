import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { authApi } from '../api/auth'
import { AuthContext } from '../auth/context'
import { LoginPage } from './LoginPage'
import { RegisterPage } from './RegisterPage'

vi.mock('../api/auth', () => ({
  authApi: {
    register: vi.fn(),
  },
}))

function renderInRouter(element) {
  return render(<MemoryRouter>{element}</MemoryRouter>)
}

describe('authentication pages', () => {
  afterEach(() => {
    cleanup()
  })

  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('asks for a username when signing in', async () => {
    const user = userEvent.setup()
    const login = vi.fn().mockResolvedValue({})

    renderInRouter(
      <AuthContext.Provider value={{ login }}>
        <LoginPage />
      </AuthContext.Provider>,
    )

    expect(screen.getByRole('textbox', { name: 'Username' })).toHaveAttribute(
      'autocomplete',
      'username',
    )
    expect(screen.queryByRole('textbox', { name: 'Email' })).not.toBeInTheDocument()

    await user.type(screen.getByRole('textbox', { name: 'Username' }), 'alice')
    await user.type(screen.getByLabelText('Password'), 'password123')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))

    await waitFor(() =>
      expect(login).toHaveBeenCalledWith({
        username: 'alice',
        password: 'password123',
      }),
    )
  })

  it('registers without asking for a country', async () => {
    const user = userEvent.setup()
    authApi.register.mockResolvedValue({
      username: 'alice',
      email: 'alice@example.com',
    })

    renderInRouter(<RegisterPage />)

    expect(screen.queryByRole('textbox', { name: 'Country code' })).not.toBeInTheDocument()

    const usernameInput = screen.getByRole('textbox', { name: 'Username' })
    expect(usernameInput).toHaveAttribute('pattern', '[A-Za-z0-9_-]{3,33}')

    await user.type(usernameInput, 'alice')
    await user.type(screen.getByRole('textbox', { name: 'Email' }), 'alice@example.com')
    await user.type(screen.getByLabelText('Password'), 'password123')
    await user.click(screen.getByRole('button', { name: 'Sign up' }))

    await waitFor(() =>
      expect(authApi.register).toHaveBeenCalledWith({
        username: 'alice',
        email: 'alice@example.com',
        password: 'password123',
      }),
    )
  })
})
