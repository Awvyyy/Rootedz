import { useCallback, useEffect, useMemo, useState } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { authApi } from '../api/auth'
import { usersApi } from '../api/users'
import { AuthContext } from './context'
import {
  clearStoredToken,
  getStoredToken,
  isTokenExpired,
  readTokenPayload,
  storeToken,
} from './session'

function getInitialToken() {
  const storedToken = getStoredToken()
  if (!storedToken || isTokenExpired(storedToken)) {
    clearStoredToken()
    return null
  }
  return storedToken
}

export function AuthProvider({ children }) {
  const queryClient = useQueryClient()
  const [token, setToken] = useState(getInitialToken)

  const currentUserQuery = useQuery({
    queryKey: ['current-user', token],
    queryFn: ({ signal }) => usersApi.me(token, signal),
    enabled: Boolean(token),
    retry: false,
    staleTime: 60_000,
  })

  const logout = useCallback(() => {
    clearStoredToken()
    setToken(null)
    queryClient.removeQueries({ queryKey: ['current-user'] })
  }, [queryClient])

  useEffect(() => {
    const handleUnauthorized = () => logout()
    window.addEventListener('rootedz:unauthorized', handleUnauthorized)
    return () =>
      window.removeEventListener('rootedz:unauthorized', handleUnauthorized)
  }, [logout])

  useEffect(() => {
    if (!token) return undefined

    const expiresAt = readTokenPayload(token)?.exp * 1000
    if (!Number.isFinite(expiresAt)) return undefined

    const timeout = window.setTimeout(
      logout,
      Math.max(0, expiresAt - Date.now() - 30_000),
    )
    return () => window.clearTimeout(timeout)
  }, [logout, token])

  const login = useCallback(async (credentials) => {
    const response = await authApi.login(credentials)
    storeToken(response.accessToken)
    setToken(response.accessToken)
    return response
  }, [])

  const refreshUser = useCallback(
    () => queryClient.invalidateQueries({ queryKey: ['current-user'] }),
    [queryClient],
  )

  const value = useMemo(
    () => ({
      token,
      user: currentUserQuery.data ?? null,
      isAuthenticated: Boolean(token),
      isLoading: Boolean(token) && currentUserQuery.isPending,
      login,
      logout,
      refreshUser,
    }),
    [
      currentUserQuery.data,
      currentUserQuery.isPending,
      login,
      logout,
      refreshUser,
      token,
    ],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
