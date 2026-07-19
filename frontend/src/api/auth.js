import { apiRequest } from './client'

export const authApi = {
  login: ({ username, password }, signal) =>
    apiRequest('/auth/login', {
      method: 'POST',
      body: { username, password },
      signal,
    }),

  register: ({ username, email, password }, signal) =>
    apiRequest('/auth/register', {
      method: 'POST',
      body: { username, email, password },
      signal,
    }),

  verifyEmail: (verificationToken, signal) =>
    apiRequest(
      `/auth/verify?token=${encodeURIComponent(verificationToken)}`,
      { signal },
    ),
}
