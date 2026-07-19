import { apiRequest } from './client'

export const branchesApi = {
  list: (rootTitle, token, page = 0, size = 25, signal) => {
    const params = new URLSearchParams()
    if (rootTitle) params.set('rootTitle', rootTitle)
    params.set('page', String(page))
    params.set('size', String(size))
    return apiRequest(`/branch?${params}`, { token, signal })
  },

  get: (branchId, token, signal) =>
    apiRequest(`/branch/${encodeURIComponent(branchId)}`, { token, signal }),

  create: (data, token) =>
    apiRequest('/branch/create', { method: 'POST', body: data, token }),

  update: (title, data, token) =>
    apiRequest(`/branch/update/${encodeURIComponent(title)}`, {
      method: 'PATCH',
      body: data,
      token,
    }),

  remove: (title, token) =>
    apiRequest(`/branch/delete/${encodeURIComponent(title)}`, {
      method: 'DELETE',
      token,
    }),

  like: (branchId, token) =>
    apiRequest(`/branch/${encodeURIComponent(branchId)}/like`, {
      method: 'POST',
      token,
    }),

  unlike: (branchId, token) =>
    apiRequest(`/branch/${encodeURIComponent(branchId)}/like`, {
      method: 'DELETE',
      token,
    }),
}
