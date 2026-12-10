
import { useCallback, useEffect, useState } from 'react'
import {
    fetchMySalesHistory,
    fetchMySalesSummary,
} from '../../api/staffSalesReport'

// Lấy ngày hiện tại theo múi giờ Việt Nam.
function getVietnamDate() {
    return new Intl.DateTimeFormat('en-CA', {
        timeZone: 'Asia/Ho_Chi_Minh',
        year: 'numeric',
        month: '2-digit',
        day: '2-digit',
    }).format(new Date())
}

// Chuyển ngày YYYY-MM-DD thành thời điểm đầu ngày tại Việt Nam.
function getVietnamStartOfDay(dateString) {
    const [year, month, day] = dateString.split('-').map(Number)

    return new Date(
        Date.UTC(year, month - 1, day, -7, 0, 0),
    ).toISOString()
}

// Chuyển ngày YYYY-MM-DD thành thời điểm đầu ngày kế tiếp tại Việt Nam.
function getVietnamNextDay(dateString) {
    const [year, month, day] = dateString.split('-').map(Number)

    return new Date(
        Date.UTC(year, month - 1, day + 1, -7, 0, 0),
    ).toISOString()
}

function formatCurrency(value) {
    return new Intl.NumberFormat('vi-VN', {
        style: 'currency',
        currency: 'VND',
        maximumFractionDigits: 0,
    }).format(value ?? 0)
}

function formatDateTime(value) {
    if (!value) return '—'

    return new Intl.DateTimeFormat('vi-VN', {
        timeZone: 'Asia/Ho_Chi_Minh',
        dateStyle: 'short',
        timeStyle: 'short',
    }).format(new Date(value))
}

function getErrorMessage(error) {
    return (
        error.response?.data?.message ||
        error.response?.data?.error ||
        error.message ||
        'Không thể tải dữ liệu báo cáo.'
    )
}

function SummaryCard({ title, value, description }) {
    return (
        <article className="staff-report__card">
            <p className="staff-report__metric-label">{title}</p>
            <p className="staff-report__metric-value">
                {value}
            </p>
            <p className="staff-report__metric-description">
                {description}
            </p>
        </article>
    )
}

export default function StaffSalesReportPage() {
    const today = getVietnamDate()

    const [fromDate, setFromDate] = useState(today)
    const [toDate, setToDate] = useState(today)

    const [summary, setSummary] = useState(null)
    const [history, setHistory] = useState([])

    const [loading, setLoading] = useState(false)
    const [error, setError] = useState('')

    const loadReport = useCallback(async () => {
        if (fromDate && toDate && fromDate > toDate) {
            setError('Ngày bắt đầu không được lớn hơn ngày kết thúc.')
            return
        }

        setLoading(true)
        setError('')

        try {
            const params = {}

            if (fromDate) {
                params.fromDate = getVietnamStartOfDay(fromDate)
            }

            if (toDate) {
                params.toDate = getVietnamNextDay(toDate)
            }

            const [summaryData, historyData] = await Promise.all([
                fetchMySalesSummary(params),
                fetchMySalesHistory(params),
            ])

            setSummary(summaryData)
            setHistory(Array.isArray(historyData) ? historyData : [])
        } catch (requestError) {
            setError(getErrorMessage(requestError))
            setSummary(null)
            setHistory([])
        } finally {
            setLoading(false)
        }
    }, [fromDate, toDate])

    useEffect(() => {
        loadReport()
    }, [loadReport])

    return (
        <section className="mx-auto w-full max-w-7xl px-4 py-8 md:px-8">
            <div className="mb-8">
                <p className="staff-report__eyebrow">
                    Khu vực nhân viên
                </p>

                <h1 className="mt-2 text-3xl font-semibold md:text-4xl">
                    Báo cáo bán vé
                </h1>

                <p className="staff-report__muted mt-3 text-sm">
                    Theo dõi các đơn bán vé do bạn tạo và các giao dịch
                    tiền mặt do bạn xác nhận.
                </p>
            </div>

            {/* Bộ lọc ngày */}
            <div className="staff-report__card mb-8">
                <h2 className="mb-4 text-lg font-semibold">
                    Lọc theo thời gian
                </h2>

                <div className="flex flex-col gap-4 md:flex-row md:items-end">
                    <div className="flex-1">
                        <label
                            htmlFor="fromDate"
                            className="staff-report__label mb-2 block text-sm"
                        >
                            Từ ngày
                        </label>

                        <input
                            id="fromDate"
                            type="date"
                            value={fromDate}
                            max={toDate || undefined}
                            onChange={(event) => setFromDate(event.target.value)}
                            className="w-full border bg-[#191718] px-4 py-3 text-[#f3efed]"
                        />
                    </div>

                    <div className="flex-1">
                        <label
                            htmlFor="toDate"
                            className="staff-report__label mb-2 block text-sm"
                        >
                            Đến ngày
                        </label>

                        <input
                            id="toDate"
                            type="date"
                            value={toDate}
                            min={fromDate || undefined}
                            onChange={(event) => setToDate(event.target.value)}
                            className="w-full border bg-[#191718] px-4 py-3 text-[#f3efed]"
                        />
                    </div>

                    <button
                        type="button"
                        onClick={loadReport}
                        disabled={loading}
                        className="staff-report__action px-6 py-3 disabled:cursor-not-allowed disabled:opacity-55"
                    >
                        {loading ? 'Đang tải...' : 'Lọc báo cáo'}
                    </button>
                </div>
            </div>

            {/* Thông báo lỗi */}
            {error && (
                <div
                    role="alert"
                    className="mb-6 rounded-xl border border-red-400/30 bg-red-500/10 p-4 text-sm text-red-200"
                >
                    {error}
                </div>
            )}

            {/* Các thẻ thống kê */}
            <div className="mb-10 grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
                <SummaryCard
                    title="Đơn đã tạo"
                    value={summary?.totalCreatedBookings ?? 0}
                    description="Số đơn bán vé bạn đã tạo và thanh toán thành công"
                />

                <SummaryCard
                    title="Doanh thu đơn đã tạo"
                    value={formatCurrency(summary?.createdRevenue)}
                    description="Tổng tiền các đơn bạn tạo"
                />

                <SummaryCard
                    title="Đơn CASH đã xác nhận"
                    value={summary?.totalConfirmedCashBookings ?? 0}
                    description="Số đơn tiền mặt bạn trực tiếp xác nhận"
                />

                <SummaryCard
                    title="Doanh thu CASH xác nhận"
                    value={formatCurrency(summary?.confirmedCashRevenue)}
                    description="Tổng tiền mặt bạn trực tiếp xác nhận"
                />
            </div>

            {/* Bảng lịch sử */}
            <div className="staff-report__card staff-report__card--table overflow-hidden">
                <div className="flex flex-col gap-2 border-b border-white/10 p-5 sm:flex-row sm:items-center sm:justify-between">
                    <div>
                        <h2 className="text-xl font-semibold">
                            Lịch sử bán vé
                        </h2>
                        <p className="staff-report__muted mt-1 text-sm">
                            Các đơn bán tại quầy có liên quan đến tài khoản của bạn.
                        </p>
                    </div>

                    <span className="staff-report__muted text-sm">
                        {history.length} đơn
                    </span>
                </div>

                {loading ? (
                    <div className="staff-report__muted p-10 text-center">
                        Đang tải dữ liệu...
                    </div>
                ) : history.length === 0 ? (
                    <div className="staff-report__muted p-10 text-center">
                        Không có đơn bán vé nào trong khoảng thời gian này.
                    </div>
                ) : (
                    <div className="staff-report__table-wrap">
                        <table className="staff-report__table w-full text-left text-sm">
                            <thead>
                            <tr>
                                <th className="px-4 py-4">Mã đơn</th>
                                <th className="px-4 py-4">Phim</th>
                                <th className="px-4 py-4">Phòng</th>
                                <th className="px-4 py-4">Người tạo</th>
                                <th className="px-4 py-4">Người xác nhận</th>
                                <th className="px-4 py-4">Thời gian tạo</th>
                                <th className="px-4 py-4">Thanh toán</th>
                                <th className="px-4 py-4 text-right">Tổng tiền</th>
                            </tr>
                            </thead>

                            <tbody>
                            {history.map((sale) => (
                                <tr
                                    key={sale.bookingId}
                                >
                                    <td className="staff-report__booking-code font-semibold">
                                        {sale.bookingCode}
                                    </td>

                                    <td className="px-4 py-4">
                                        {sale.movieTitle || '—'}
                                    </td>

                                    <td className="px-4 py-4">
                                        {sale.roomName || '—'}
                                    </td>

                                    <td className="px-4 py-4">
                                        {sale.createdByEmployeeName || '—'}
                                    </td>

                                    <td className="px-4 py-4">
                                        {sale.confirmedByEmployeeName || 'Tự động'}
                                    </td>

                                    <td className="whitespace-nowrap">
                                        {formatDateTime(sale.createdAt)}
                                    </td>

                                    <td>
                                            <span className="font-medium">
                                                {sale.paymentMethod || '—'}
                                            </span>
                                    </td>

                                    <td className="staff-report__numeric whitespace-nowrap font-semibold">
                                        {formatCurrency(sale.totalAmount)}
                                    </td>
                                </tr>
                            ))}
                            </tbody>
                        </table>
                    </div>
                )}
            </div>

            <p className="staff-report__muted mt-4 text-sm">
                Lưu ý: Doanh thu tạo đơn và doanh thu xác nhận CASH là hai
                cách thống kê trách nhiệm nhân viên, không cộng hai chỉ số
                này với nhau để tính tổng doanh thu của rạp.
            </p>
        </section>
    )
}
