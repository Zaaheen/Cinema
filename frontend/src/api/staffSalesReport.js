
import { apiClient } from './client'

// Lấy số liệu tổng hợp doanh thu của nhân viên đang đăng nhập.
export async function fetchMySalesSummary(params = {}) {
    const { data } = await apiClient.get('/staff/sales-reports/summary', {
        params,
    })

    return data.data ?? data
}

// Lấy lịch sử các đơn bán vé tại quầy của nhân viên đang đăng nhập.
export async function fetchMySalesHistory(params = {}) {
    const { data } = await apiClient.get('/staff/sales-reports/history', {
        params,
    })

    return data.data ?? data
}
