import { apiRequest } from './client'

export const rootsApi = {
  list: (page = 0, size = 25, signal) =>
    apiRequest(`/root?page=${page}&size=${size}`, { signal }),

  get: (title, signal) =>
    apiRequest(`/root/${encodeURIComponent(title)}`, { signal }),

  create: (data, token) =>
    apiRequest('/root/create', { method: 'POST', body: data, token }),

  update: (title, data, token) =>
    apiRequest(`/root/update/${encodeURIComponent(title)}`, {
      method: 'PATCH',
      body: data,
      token,
    }),

  remove: (title, token) =>
    apiRequest(`/root/${encodeURIComponent(title)}`, {
      method: 'DELETE',
      token,
    }),
}
