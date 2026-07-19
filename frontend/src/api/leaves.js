import { apiRequest } from './client'

export const leavesApi = {
  list: (branchId, token, page = 0, size = 25, signal) =>
    apiRequest(`/leaves/branch/${encodeURIComponent(branchId)}?page=${page}&size=${size}`, {
      token,
      signal,
    }),

  create: (data, token) =>
    apiRequest('/leaves/create', { method: 'POST', body: data, token }),

  update: (leafId, data, token) =>
    apiRequest(`/leaves/${encodeURIComponent(leafId)}`, {
      method: 'PATCH',
      body: data,
      token,
    }),

  remove: (leafId, token) =>
    apiRequest(`/leaves/${encodeURIComponent(leafId)}`, {
      method: 'DELETE',
      token,
    }),

  like: (leafId, token) =>
    apiRequest(`/leaves/like/${encodeURIComponent(leafId)}`, {
      method: 'POST',
      token,
    }),

  unlike: (leafId, token) =>
    apiRequest(`/leaves/unlike/${encodeURIComponent(leafId)}`, {
      method: 'DELETE',
      token,
    }),
}
