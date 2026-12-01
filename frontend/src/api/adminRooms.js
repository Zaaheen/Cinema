import { apiClient } from './client'

export async function getAdminRoom(roomId, { signal } = {}) {
  const { data } = await apiClient.get(`/admin/rooms/${roomId}`, { signal })
  return data.data
}

export async function createAdminRoom(payload) {
  const { data } = await apiClient.post('/admin/rooms', payload)
  return data.data
}

export async function updateAdminRoom(roomId, payload) {
  const { data } = await apiClient.put(`/admin/rooms/${roomId}`, payload)
  return data.data
}

export async function createAdminSeat(roomId, payload) {
  const { data } = await apiClient.post(`/admin/rooms/${roomId}/seats`, payload)
  return data.data
}

export async function updateAdminSeat(roomId, seatId, payload) {
  const { data } = await apiClient.put(`/admin/rooms/${roomId}/seats/${seatId}`, payload)
  return data.data
}
