import { apiClient } from './client'

// Tra cứu đơn theo mã đơn để chuẩn bị check-in.
export async function lookupCheckIn(bookingCode, config = {}) {
  const { data } = await apiClient.get(
    `/staff/check-in/${encodeURIComponent(bookingCode)}`,
    config,
  )

  return data.data ?? data
}

// Xác nhận check-in và lấy bộ vé để in tại quầy.
export async function confirmCheckIn(bookingCode) {
  const { data } = await apiClient.post(
    `/staff/check-in/${encodeURIComponent(bookingCode)}/confirm`,
  )

  return data.data ?? data
}
