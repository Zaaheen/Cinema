import { apiClient } from './client'

export async function getAdminStaff({ q = '', status = '', page = 0, size = 20, signal } = {}) {
  const { data } = await apiClient.get('/admin/staff', { params: { q: q || undefined, status: status || undefined, page, size }, signal })
  return data.data
}

export async function getAdminStaffMember(staffId, { signal } = {}) {
  const { data } = await apiClient.get(`/admin/staff/${staffId}`, { signal })
  return data.data
}

export async function createAdminStaff(payload) {
  const { data } = await apiClient.post('/admin/staff', payload)
  return data.data
}

export async function updateAdminStaff(staffId, payload) {
  const { data } = await apiClient.put(`/admin/staff/${staffId}`, payload)
  return data.data
}

export async function deleteAdminStaff(staffId) {
  const { data } = await apiClient.delete(`/admin/staff/${staffId}`)
  return data.data
}

export async function getAccountRole(userId) {
  const { data } = await apiClient.get(`/admin/staff/accounts/${userId}/role`)
  return data.data
}

export async function changeAccountRole(userId, role) {
  const { data } = await apiClient.patch(`/admin/staff/accounts/${userId}/role`, { role })
  return data.data
}
