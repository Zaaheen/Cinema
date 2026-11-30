import { apiClient } from './client'

export async function createBooking(showtimeId, seatIds) {
  const { data } = await apiClient.post('/bookings', { showtimeId, seatIds })
  return data.data
}

export async function fetchBooking(bookingId, config = {}) {
  const { data } = await apiClient.get(`/bookings/${bookingId}`, config)
  return data.data
}

export async function fetchMyBookings(config = {}) {
  const { data } = await apiClient.get('/members/me/bookings', config)
  return data.data
}

export async function fetchBookingTickets(bookingId, config = {}) {
  const { data } = await apiClient.get(`/bookings/${bookingId}/tickets`, config)
  return data.data
}

export async function createVnpayPayment(bookingId) {
  const { data } = await apiClient.post('/payments/vnpay/create', { bookingId })
  return data.data
}

export async function fetchPayment(paymentId, config = {}) {
  const { data } = await apiClient.get(`/payments/${paymentId}`, config)
  return data.data
}

export async function updateCheckout(bookingId, checkout) {
  const { data } = await apiClient.put(`/bookings/${bookingId}/checkout`, checkout)
  return data.data
}

export async function cancelBooking(bookingId) {
  const { data } = await apiClient.post(`/bookings/${bookingId}/cancel`)
  return data.data
}

export async function fetchMyPoints(config = {}) {
  const { data } = await apiClient.get('/members/me/points', config)
  return data.data
}

export async function fetchPendingRefunds() {
  const { data } = await apiClient.get('/admin/bookings/refunds/pending')
  return data.data
}

export async function confirmRefund(bookingId, confirmation) {
  const { data } = await apiClient.post(`/admin/bookings/${bookingId}/refund-confirmation`, confirmation)
  return data.data
}

export async function adminCancelBooking(bookingId, reason) {
  const { data } = await apiClient.post(`/admin/bookings/${bookingId}/cancel`, { reason })
  return data.data
}
