import { apiRequest } from './client'

export const usersApi = {
  me: (token, signal) => apiRequest('/user/me', { token, signal }),

  get: (username, signal) =>
    apiRequest(`/user/${encodeURIComponent(username)}`, { signal }),

  resendVerification: (token) =>
    apiRequest('/user/resendVerification', { method: 'POST', token }),

  changeUsername: (newUsername, token) =>
    apiRequest('/user/changeUsername', {
      method: 'PATCH',
      body: { newUsername },
      token,
    }),

  changeCountry: (newCountryCode, token) =>
    apiRequest('/user/changeCountry', {
      method: 'PATCH',
      body: { newCountryCode },
      token,
    }),

  changeProfilePicture: (profilePictureUrl, token) =>
    apiRequest('/user/changeProfilePicture', {
      method: 'PATCH',
      body: { profilePictureUrl },
      token,
    }),

  changeEmail: (newEmail, password, token) =>
    apiRequest('/user/changeEmail', {
      method: 'PATCH',
      body: { newEmail, password },
      token,
    }),

  changePassword: (oldPassword, newPassword, token) =>
    apiRequest('/user/changePassword', {
      method: 'PATCH',
      body: { oldPassword, newPassword },
      token,
    }),

  remove: (password, token) =>
    apiRequest('/user/delete', {
      method: 'DELETE',
      body: { password },
      token,
    }),
}
