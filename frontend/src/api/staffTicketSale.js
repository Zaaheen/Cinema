
import { apiClient } from './client'

// Tạo đơn bán vé tại quầy và giữ ghế trong 5 phút.
export async function createCounterSaleHold(
    showtimeId,
    seatIds,
    customerContact = ''
) {
    const { data } = await apiClient.post('/staff/ticket-sales/holds', {
        showtimeId,
        seatIds,
        customerContact: customerContact.trim() || null,
    })

    return data.data ?? data
}

// Xác nhận bán vé tại quầy bằng tiền mặt.
export async function confirmCounterSale(bookingId) {
    const { data } = await apiClient.post(
        `/staff/ticket-sales/${bookingId}/confirm`
    )

    return data.data ?? data
}

// Tạo yêu cầu thanh toán VNPAY cho đơn bán vé tại quầy.
export async function createCounterSaleVnpayPayment(bookingId) {
    const { data } = await apiClient.post(
        `/staff/ticket-sales/${bookingId}/vnpay/create`
    )

    return data.data ?? data
}

// Lấy thông tin đơn bán vé tại quầy.
export async function fetchCounterSale(bookingId, config = {}) {
    const { data } = await apiClient.get(
        `/staff/ticket-sales/${bookingId}`,
        config
    )

    return data.data ?? data
}
// Tra cứu thông tin thành viên tại quầy
export async function lookupStaffMember(keyword) {
    const { data } = await apiClient.get('/staff/members/lookup', {
        params: {
            keyword: keyword.trim()
        }
    })

    return data.data ?? data
}

// Cập nhật combo, khuyến mãi và điểm sử dụng cho đơn vé
export async function updateCounterSaleCheckout(bookingId, checkout) {
    const { data } = await apiClient.put(
        `/staff/ticket-sales/${bookingId}/checkout`,
        {
            combos: checkout.combos || [],
            promotionId: checkout.promotionId || null,
            pointsUsed: Number(checkout.pointsUsed || 0)
        }
    )

    return data.data ?? data
}