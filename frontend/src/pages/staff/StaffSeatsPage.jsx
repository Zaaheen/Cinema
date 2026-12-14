import CinemaSeatMap from '../../components/CinemaSeatMap'
import { PrintableTickets } from '../../components/PrintableTickets'
import '../../styles/christmas-staff.css'
import '../../styles/staff-sale.css'
import { useEffect, useMemo, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import QRCode from 'qrcode'
import {
    fetchSeatMap,
    fetchCombos,
    fetchPromotions,
} from '../../api/catalog'
import {
    createCounterSaleHold,
    confirmCounterSale,
    createCounterSaleVnpayPayment,
    fetchCounterSale,
    updateCounterSaleCheckout,
    lookupStaffMember,
} from '../../api/staffTicketSale'

const currency = new Intl.NumberFormat('vi-VN', {
    style: 'currency',
    currency: 'VND',
})

function getErrorMessage(error) {
    return (
        error.response?.data?.message ||
        error.response?.data?.error ||
        error.message ||
        'Đã xảy ra lỗi. Vui lòng thử lại.'
    )
}

// Tạo mã QR cho từng vé đã thanh toán.
function TicketQr({ ticket }) {
    const [qrImage, setQrImage] = useState('')
    const [qrError, setQrError] = useState('')

    useEffect(() => {
        let cancelled = false

        async function generateQr() {
            try {
                setQrError('')

                const image = await QRCode.toDataURL(
                    ticket.ticketCode,
                    {
                        width: 220,
                        margin: 2,
                        errorCorrectionLevel: 'H',
                    }
                )

                if (!cancelled) {
                    setQrImage(image)
                }
            } catch {
                if (!cancelled) {
                    setQrError('Không thể tạo mã QR.')
                }
            }
        }

        if (ticket.ticketCode) {
            generateQr()
        }

        return () => {
            cancelled = true
        }
    }, [ticket.ticketCode])

    return (
        <article className="sale-ticket" aria-label={'Vé ' + ticket.seatLabel}>
            <h4>Ghế {ticket.seatLabel}</h4>

            {qrImage ? (
                <img
                    src={qrImage}
                    alt={'Mã QR vé ' + ticket.ticketCode}
                />
            ) : (
                <p className="sale-ticket__status" role={qrError ? 'alert' : 'status'}>
                    {qrError || 'Đang tạo mã QR...'}
                </p>
            )}

            <p className="sale-ticket__code">{ticket.ticketCode}</p>

            <p className="sale-ticket__status">
                Trạng thái:{' '}
                <strong>
                    {ticket.status === 'CHECKED_IN'
                        ? 'Đã sử dụng'
                        : ticket.status === 'ISSUED'
                            ? 'Chưa sử dụng'
                            : ticket.status}
                </strong>
            </p>
        </article>
    )
}

export default function StaffSeatsPage() {
    const [searchParams] = useSearchParams()
    const [memberKeyword, setMemberKeyword] = useState('')
    const [member, setMember] = useState(null)
    const [memberError, setMemberError] = useState('')
    const [lookingUpMember, setLookingUpMember] = useState(false)

    const [combos, setCombos] = useState([])
    const [promotions, setPromotions] = useState([])
    const [comboQuantities, setComboQuantities] = useState({})
    const [promotionId, setPromotionId] = useState('')
    const [pointsUsed, setPointsUsed] = useState(0)

    const [checkoutLoading, setCheckoutLoading] = useState(false)
    const [checkoutSaved, setCheckoutSaved] = useState(false)
    const showtimeId = Number(searchParams.get('showtimeId'))
    const [seatMap, setSeatMap] = useState(null)
    const [selectedSeatIds, setSelectedSeatIds] = useState([])
    const [customerContact, setCustomerContact] = useState('')
    const [booking, setBooking] = useState(null)
    const [paymentUrl, setPaymentUrl] = useState('')
    const [error, setError] = useState('')
    const [loading, setLoading] = useState(true)
    const [submitting, setSubmitting] = useState(false)
    const [confirming, setConfirming] = useState(false)
    const [creatingVnpay, setCreatingVnpay] = useState(false)
    const [checkingPayment, setCheckingPayment] = useState(false)
    const [serverOffset, setServerOffset] = useState(0)
    const [currentTime, setCurrentTime] = useState(Date.now())

    async function loadSeatMap() {
        if (!Number.isInteger(showtimeId) || showtimeId <= 0) {
            setError('Mã suất chiếu không hợp lệ.')
            setLoading(false)
            return
        }

        try {
            setLoading(true)
            setError('')

            const result = await fetchSeatMap(showtimeId)

            setSeatMap(result)
            setServerOffset(
                new Date(result.serverTime).getTime() - Date.now()
            )
        } catch (requestError) {
            setError(getErrorMessage(requestError))
        } finally {
            setLoading(false)
        }
    }

    useEffect(() => {
        loadSeatMap()
    }, [showtimeId])
    // Tải danh sách combo và khuyến mãi từ Backend.
    useEffect(() => {
        let active = true

        async function loadCheckoutOptions() {
            try {
                const [comboResult, promotionResult] = await Promise.all([
                    fetchCombos(),
                    fetchPromotions(),
                ])

                if (!active) return

                setCombos(comboResult || [])
                setPromotions(promotionResult || [])
            } catch (requestError) {
                if (active) {
                    setError(getErrorMessage(requestError))
                }
            }
        }

        loadCheckoutOptions()

        return () => {
            active = false
        }
    }, [])

    // Cập nhật đồng hồ đếm ngược thời gian giữ ghế.
    useEffect(() => {
        if (!booking || booking.status !== 'PENDING_PAYMENT') {
            return undefined
        }

        const timer = window.setInterval(() => {
            setCurrentTime(Date.now())
        }, 1000)

        return () => window.clearInterval(timer)
    }, [booking])

    // Tự động lấy lại trạng thái đơn trong lúc chờ VNPAY.
    useEffect(() => {
        if (
            !booking?.id ||
            booking.status !== 'PENDING_PAYMENT' ||
            !paymentUrl
        ) {
            return undefined
        }

        let active = true

        const timer = window.setInterval(async () => {
            try {
                const result = await fetchCounterSale(booking.id)

                if (!active) return

                setBooking(result)

                if (result.status === 'PAID') {
                    setPaymentUrl('')
                    await loadSeatMap()
                }
            } catch {
                // Giữ nguyên trạng thái hiện tại.
                // Nhân viên có thể bấm kiểm tra thủ công.
            }
        }, 5000)

        return () => {
            active = false
            window.clearInterval(timer)
        }
    }, [booking?.id, booking?.status, paymentUrl])

    const seats = useMemo(() => {
        if (!seatMap?.seats) return []

        return [...seatMap.seats].sort((a, b) => {
            const rowCompare = a.rowLabel.localeCompare(b.rowLabel)
            return rowCompare || a.seatNumber - b.seatNumber
        })
    }, [seatMap])

    const remainingSeconds = booking?.expiresAt
        ? Math.max(
            0,
            Math.ceil(
                (
                    new Date(booking.expiresAt).getTime() -
                    (currentTime + serverOffset)
                ) / 1000
            )
        )
        : 0

    const selectedSeats = seats.filter((seat) =>
        selectedSeatIds.includes(seat.id)
    )

    const estimatedTotal = selectedSeats.reduce(
        (total, seat) => total + Number(seat.unitPrice || 0),
        0
    )

    function toggleSeat(seat) {
        if (booking || seat.availability !== 'AVAILABLE') return

        setSelectedSeatIds((current) =>
            current.includes(seat.id)
                ? current.filter((id) => id !== seat.id)
                : [...current, seat.id]
        )
    }
    // Tìm hội viên bằng số điện thoại, email hoặc mã hội viên.
    async function handleLookupMember() {
        const keyword = memberKeyword.trim()

        if (!keyword) {
            setMemberError('Vui lòng nhập số điện thoại, email hoặc mã hội viên.')
            return
        }

        try {
            setLookingUpMember(true)
            setMemberError('')
            setMember(null)

            const result = await lookupStaffMember(keyword)

            if (!result || !result.id) {
                setMemberError('Không tìm thấy hội viên.')
                return
            }

            setMember(result)

            // Dùng thông tin liên hệ của hội viên khi tạo đơn giữ ghế.
            setCustomerContact(result.phone || result.email || keyword)

        } catch (requestError) {
            setMemberError(getErrorMessage(requestError))
        } finally {
            setLookingUpMember(false)
        }
    }
    // Tạo đơn bán vé và giữ ghế.
    async function handleCreateHold() {
        if (selectedSeatIds.length === 0) {
            setError('Bạn chưa chọn ghế.')
            return
        }

        try {
            setSubmitting(true)
            setError('')

            const result = await createCounterSaleHold(
                showtimeId,
                selectedSeatIds,
                customerContact
            )

            setBooking(result)
            setCheckoutSaved(false)
            setComboQuantities({})
            setPromotionId('')
            setPointsUsed(0)
            setPaymentUrl('')
            setSelectedSeatIds([])
            setCurrentTime(Date.now())
        } catch (requestError) {
            setError(getErrorMessage(requestError))
            await loadSeatMap()
        } finally {
            setSubmitting(false)
        }
    }
    // Lưu combo, khuyến mãi và điểm sử dụng vào đơn hàng.
    async function handleSaveCheckout() {
        if (!booking?.id) {
            setError('Chưa có đơn hàng để cập nhật.')
            return
        }

        const selectedCombos = Object.entries(comboQuantities)
            .filter(([, quantity]) => Number(quantity) > 0)
            .map(([comboId, quantity]) => ({
                comboId: Number(comboId),
                quantity: Number(quantity),
            }))

        const points = Number(pointsUsed || 0)

        if (!Number.isInteger(points) || points < 0) {
            setError('Số điểm sử dụng không hợp lệ.')
            return
        }

        if (points > 0 && !member) {
            setError('Chỉ hội viên mới được sử dụng điểm tích lũy.')
            return
        }

        if (member && points > Number(member.availablePoints || 0)) {
            setError('Số điểm sử dụng vượt quá điểm hiện có.')
            return
        }

        try {
            setCheckoutLoading(true)
            setError('')
            setCheckoutSaved(false)

            const result = await updateCounterSaleCheckout(
                booking.id,
                {
                    combos: selectedCombos,
                    promotionId: promotionId ? Number(promotionId) : null,
                    pointsUsed: points,
                }
            )

            setBooking(result)
            setCheckoutSaved(true)

        } catch (requestError) {
            setError(getErrorMessage(requestError))
        } finally {
            setCheckoutLoading(false)
        }
    }
    // Xác nhận thanh toán tiền mặt.
    async function handleConfirmCash() {
        if (!booking?.id || remainingSeconds <= 0) {
            setError('Đơn giữ ghế đã hết hạn hoặc không hợp lệ.')
            return
        }

        try {
            setConfirming(true)
            setError('')

            const result = await confirmCounterSale(booking.id)

            setBooking(result)
            setPaymentUrl('')
            await loadSeatMap()
        } catch (requestError) {
            setError(getErrorMessage(requestError))
        } finally {
            setConfirming(false)
        }
    }

    // Tạo link thanh toán VNPAY.
    async function handleCreateVnpayPayment() {
        if (!booking?.id || remainingSeconds <= 0) {
            setError('Đơn giữ ghế đã hết hạn hoặc không hợp lệ.')
            return
        }

        try {
            setCreatingVnpay(true)
            setError('')

            const result = await createCounterSaleVnpayPayment(booking.id)

            if (!result.paymentUrl) {
                throw new Error('Backend không trả về đường dẫn thanh toán VNPAY.')
            }

            setPaymentUrl(result.paymentUrl)
        } catch (requestError) {
            setError(getErrorMessage(requestError))
        } finally {
            setCreatingVnpay(false)
        }
    }

    // Kiểm tra trạng thái thanh toán từ backend.
    async function handleCheckPayment() {
        if (!booking?.id) return

        try {
            setCheckingPayment(true)
            setError('')

            const result = await fetchCounterSale(booking.id)

            setBooking(result)

            if (result.status === 'PAID') {
                setPaymentUrl('')
                await loadSeatMap()
            } else if (result.status === 'PENDING_PAYMENT') {
                setError(
                    'Backend chưa xác nhận thanh toán thành công. Vui lòng chờ hoặc kiểm tra lại.'
                )
            }
        } catch (requestError) {
            setError(getErrorMessage(requestError))
        } finally {
            setCheckingPayment(false)
        }
    }

    function handleNewSale() {
        setBooking(null)
        setPaymentUrl('')
        setSelectedSeatIds([])
        setCustomerContact('')

        setMemberKeyword('')
        setMember(null)
        setMemberError('')

        setComboQuantities({})
        setPromotionId('')
        setPointsUsed(0)

        setCheckoutSaved(false)
        setCheckoutLoading(false)

        setError('')
        loadSeatMap()
    }

    // Chờ QR của đủ số vé được tạo xong rồi mới mở hộp thoại in.
    function handlePrintTickets() {
        const expected = (booking?.tickets || [])
            .filter((ticket) => ticket.status === 'ISSUED')
            .length
        let attempts = 0

        function printWhenReady() {
            const ready = document.querySelectorAll('.print-ticket-area img').length
            if (ready >= expected || attempts >= 25) {
                window.print()
                return
            }
            attempts += 1
            window.setTimeout(printWhenReady, 100)
        }

        printWhenReady()
    }

    const printableTicketCount = (booking?.tickets || [])
        .filter((ticket) => ticket.status === 'ISSUED')
        .length

    if (loading) {
        return (
            <main className="page-container staff-sale-page staff-sale-page--message">
                <div className="sale-loading" role="status" aria-live="polite">
                    <span className="sale-loading__dot" aria-hidden="true" />
                    Đang tải sơ đồ ghế...
                </div>
            </main>
        )
    }

    if (!seatMap) {
        return (
            <main className="page-container staff-sale-page staff-sale-page--message">
                <section className="sale-card sale-empty-state" role="alert">
                    <p className="sale-eyebrow">QUẦY VÉ</p>
                    <h1>Chưa tải được sơ đồ ghế</h1>
                    <p>{error || 'Vui lòng kiểm tra kết nối rồi thử lại.'}</p>
                    <button type="button" className="sale-button sale-button--primary" onClick={loadSeatMap}>
                        Thử tải lại
                    </button>
                </section>
            </main>
        )
    }

    return (
        <main className="page-container staff-sale-page">
            <header className="sale-page-heading">
                <div>
                    <p className="sale-eyebrow">QUẦY VÉ · BÁN TẠI CHỖ</p>
                    <h1>Bán vé tại quầy</h1>
                    <p className="sale-page-heading__subtitle">
                        Chọn ghế, thêm ưu đãi cho khách và hoàn tất thanh toán.
                    </p>
                </div>
                <span className={'sale-status sale-status--' + (seatMap.salesOpen ? 'open' : 'closed')} role="status">
                    <span className="sale-status__dot" aria-hidden="true" />
                    {seatMap.salesOpen ? 'Đang mở bán' : 'Đã đóng bán'}
                </span>
            </header>

            <section className="sale-showtime" aria-label="Thông tin suất chiếu">
                <div className="sale-showtime__movie">
                    <span className="sale-field-label">Phim</span>
                    <h2>{seatMap.showtime.movieTitle}</h2>
                </div>
                <div className="sale-showtime__detail">
                    <span className="sale-field-label">Suất chiếu</span>
                    <strong>
                        {new Date(seatMap.showtime.startsAt).toLocaleString(
                            'vi-VN',
                            { timeZone: 'Asia/Ho_Chi_Minh' }
                        )}
                    </strong>
                </div>
                <div className="sale-showtime__detail">
                    <span className="sale-field-label">Phòng chiếu</span>
                    <strong>{seatMap.showtime.roomName}</strong>
                </div>
            </section>

            {error && (
                <div className="sale-alert" role="alert">
                    <span className="sale-alert__icon" aria-hidden="true">!</span>
                    <p>{error}</p>
                </div>
            )}

            <div className="sale-layout">
                <section className="sale-card sale-seat-card" aria-labelledby="seat-map-heading">
                    <div className="sale-section-heading">
                        <div>
                            <p className="sale-step">BƯỚC 1</p>
                            <h2 id="seat-map-heading">Chọn ghế</h2>
                        </div>
                        <span className="sale-count">
                            {selectedSeatIds.length} ghế đã chọn
                        </span>
                    </div>
                    <p className="sale-section-help">
                        Chọn một hoặc nhiều ghế còn trống. Bạn có thể cuộn ngang trong sơ đồ nếu phòng có nhiều ghế.
                    </p>

                    <CinemaSeatMap
                        seats={seats}
                        selectedSeatIds={selectedSeatIds}
                        onToggleSeat={toggleSeat}
                        disabled={!seatMap.salesOpen || Boolean(booking)}
                    />

                    {!seatMap.salesOpen && (
                        <p className="sale-inline-note">
                            Suất chiếu hiện đã đóng bán nên không thể giữ thêm ghế.
                        </p>
                    )}
                </section>

                <aside className="sale-card sale-order-card" aria-labelledby="sale-order-heading">
                    {!booking ? (
                        <>
                            <div className="sale-section-heading sale-section-heading--compact">
                                <div>
                                    <p className="sale-step">BƯỚC 2</p>
                                    <h2 id="sale-order-heading">Thông tin khách</h2>
                                </div>
                            </div>
                            <p className="sale-section-help">
                                Tra cứu hội viên để áp dụng điểm tích lũy, hoặc nhập thông tin liên hệ của khách.
                            </p>

                            <form className="sale-form-block" onSubmit={(event) => { event.preventDefault(); handleLookupMember() }}>
                                <label className="sale-label" htmlFor="memberKeyword">
                                    Tìm hội viên
                                </label>
                                <p className="sale-field-hint" id="member-search-hint">
                                    Số điện thoại, email hoặc mã hội viên
                                </p>
                                <div className="sale-input-row">
                                    <input
                                        id="memberKeyword"
                                        type="text"
                                        value={memberKeyword}
                                        onChange={(event) => setMemberKeyword(event.target.value)}
                                        placeholder="Nhập thông tin hội viên"
                                        aria-describedby={memberError ? 'member-search-hint member-search-error' : 'member-search-hint'}
                                    />
                                    <button
                                        type="submit"
                                        className="sale-button sale-button--secondary"
                                        disabled={lookingUpMember}
                                    >
                                        {lookingUpMember ? 'Đang tìm...' : 'Tra cứu'}
                                    </button>
                                </div>
                                {memberError && (
                                    <p className="sale-field-error" id="member-search-error" role="alert">
                                        {memberError}
                                    </p>
                                )}
                            </form>

                            {member && (
                                <div className="sale-member-card" role="status">
                                    <div className="sale-member-card__top">
                                        <div>
                                            <span className="sale-field-label">Hội viên</span>
                                            <strong>{member.fullName}</strong>
                                        </div>
                                        <button
                                            type="button"
                                            className="sale-text-button"
                                            onClick={() => {
                                                setMember(null)
                                                setMemberKeyword('')
                                                setMemberError('')
                                                setCustomerContact('')
                                                setPointsUsed(0)
                                            }}
                                        >
                                            Bỏ chọn
                                        </button>
                                    </div>
                                    <div className="sale-member-card__details">
                                        <span>Mã {member.memberCode}</span>
                                        <span>{Number(member.availablePoints || 0).toLocaleString('vi-VN')} điểm</span>
                                    </div>
                                </div>
                            )}

                            <div className="sale-form-block">
                                <label className="sale-label" htmlFor="customerContact">
                                    Liên hệ khách hàng <span>(không bắt buộc)</span>
                                </label>
                                <input
                                    id="customerContact"
                                    type="text"
                                    value={customerContact}
                                    onChange={(event) => setCustomerContact(event.target.value)}
                                    placeholder="Số điện thoại hoặc email"
                                />
                            </div>

                            <div className="sale-order-summary">
                                <div className="sale-order-summary__top">
                                    <h3>Tóm tắt đơn</h3>
                                    <span>{selectedSeatIds.length} ghế</span>
                                </div>
                                {selectedSeats.length > 0 ? (
                                    <ul className="sale-seat-chips" aria-label="Ghế đã chọn">
                                        {selectedSeats.map((seat) => (
                                            <li key={seat.id}>
                                                {seat.label || (seat.rowLabel + seat.seatNumber)}
                                            </li>
                                        ))}
                                    </ul>
                                ) : (
                                    <p className="sale-empty-hint">Chọn ghế trên sơ đồ để bắt đầu.</p>
                                )}
                                <div className="sale-total">
                                    <span>Tiền vé tạm tính</span>
                                    <strong>{currency.format(estimatedTotal)}</strong>
                                </div>
                            </div>

                            <button
                                type="button"
                                className="sale-button sale-button--primary sale-button--full"
                                disabled={submitting || selectedSeatIds.length === 0 || !seatMap.salesOpen}
                                onClick={handleCreateHold}
                            >
                                {submitting ? 'Đang giữ ghế...' : 'Giữ ghế trong 5 phút'}
                            </button>
                            <p className="sale-button-hint">
                                Ghế chỉ được giữ sau khi bạn tạo đơn.
                            </p>
                        </>
                    ) : (
                        <>
                            <div className="sale-section-heading sale-section-heading--compact">
                                <div>
                                    <p className="sale-step">ĐƠN ĐANG XỬ LÝ</p>
                                    <h2 id="sale-order-heading">Chi tiết đơn</h2>
                                </div>
                                <span className={'sale-status sale-status--' + booking.status.toLowerCase()}>
                                    {booking.status === 'PENDING_PAYMENT'
                                        ? 'Chờ thanh toán'
                                        : booking.status === 'PAID'
                                            ? 'Đã thanh toán'
                                            : booking.status === 'EXPIRED'
                                                ? 'Hết hạn'
                                                : booking.status === 'CANCELLED'
                                                    ? 'Đã hủy'
                                                    : booking.status}
                                </span>
                            </div>

                            <div className="sale-order-summary">
                                <div className="sale-booking-code">
                                    <span className="sale-field-label">Mã đơn</span>
                                    <strong>{booking.bookingCode}</strong>
                                </div>
                                <div className="sale-booking-seats">
                                    <span className="sale-field-label">Ghế</span>
                                    <strong>{booking.seats?.map((seat) => seat.label).join(', ') || '—'}</strong>
                                </div>
                                <div className="sale-total sale-total--large">
                                    <span>Tổng thanh toán</span>
                                    <strong>{currency.format(booking.totalAmount || 0)}</strong>
                                </div>
                            </div>

                            {booking.status === 'PENDING_PAYMENT' && (
                                <>
                                    <div className={'sale-countdown' + (remainingSeconds <= 60 ? ' sale-countdown--urgent' : '')} role="timer" aria-live="off">
                                        <span>Thời gian giữ ghế còn</span>
                                        <strong>
                                            {Math.floor(remainingSeconds / 60)}:
                                            {String(remainingSeconds % 60).padStart(2, '0')}
                                        </strong>
                                    </div>

                                    <section className="sale-form-section" aria-labelledby="checkout-options-heading">
                                        <div>
                                            <p className="sale-step">TÙY CHỌN</p>
                                            <h3 id="checkout-options-heading">Combo & ưu đãi</h3>
                                        </div>

                                        <div className="sale-form-block">
                                            <span className="sale-label">Combo bắp nước</span>
                                            {combos.filter((combo) => combo.active).length === 0 ? (
                                                <p className="sale-empty-hint">Hiện chưa có combo đang hoạt động.</p>
                                            ) : (
                                                <div className="sale-combo-list">
                                                    {combos.filter((combo) => combo.active).map((combo) => (
                                                        <div className="sale-combo" key={combo.id}>
                                                            <div className="sale-combo__info">
                                                                <strong>{combo.name}</strong>
                                                                {combo.description && <span>{combo.description}</span>}
                                                                <span>{currency.format(combo.price)}</span>
                                                            </div>
                                                            <label className="sale-quantity">
                                                                <span className="sale-visually-hidden">{'Số lượng ' + combo.name}</span>
                                                                <input
                                                                    type="number"
                                                                    min="0"
                                                                    max="10"
                                                                    value={comboQuantities[combo.id] || 0}
                                                                    onChange={(event) => {
                                                                        const quantity = Math.min(
                                                                            10,
                                                                            Math.max(0, Number(event.target.value) || 0)
                                                                        )
                                                                        setComboQuantities((current) => ({
                                                                            ...current,
                                                                            [combo.id]: quantity,
                                                                        }))
                                                                        setCheckoutSaved(false)
                                                                    }}
                                                                />
                                                            </label>
                                                        </div>
                                                    ))}
                                                </div>
                                            )}
                                        </div>

                                        <div className="sale-form-block">
                                            <label className="sale-label" htmlFor="promotionId">Khuyến mãi</label>
                                            <select
                                                id="promotionId"
                                                value={promotionId}
                                                onChange={(event) => {
                                                    setPromotionId(event.target.value)
                                                    setCheckoutSaved(false)
                                                }}
                                            >
                                                <option value="">Không sử dụng khuyến mãi</option>
                                                {promotions.map((promotion) => (
                                                    <option key={promotion.id} value={promotion.id}>
                                                        {promotion.title}
                                                    </option>
                                                ))}
                                            </select>
                                        </div>

                                        <div className="sale-form-block">
                                            <label className="sale-label" htmlFor="pointsUsed">
                                                Điểm tích lũy <span>(chỉ dành cho hội viên)</span>
                                            </label>
                                            <p className="sale-field-hint">
                                                Điểm hiện có: {Number(member?.availablePoints || 0).toLocaleString('vi-VN')}
                                            </p>
                                            <input
                                                id="pointsUsed"
                                                type="number"
                                                min="0"
                                                max={Number(member?.availablePoints || 0)}
                                                disabled={!member}
                                                value={pointsUsed}
                                                onChange={(event) => {
                                                    setPointsUsed(Math.max(0, Number(event.target.value) || 0))
                                                    setCheckoutSaved(false)
                                                }}
                                            />
                                            {!member && (
                                                <p className="sale-inline-note">
                                                    Tra cứu hội viên trước khi sử dụng điểm.
                                                </p>
                                            )}
                                        </div>

                                        <button
                                            type="button"
                                            className="sale-button sale-button--secondary sale-button--full"
                                            disabled={checkoutLoading || remainingSeconds <= 0}
                                            onClick={handleSaveCheckout}
                                        >
                                            {checkoutLoading ? 'Đang cập nhật...' : 'Lưu combo và ưu đãi'}
                                        </button>
                                        {checkoutSaved && (
                                            <p className="sale-save-confirmation" role="status">
                                                Thông tin đơn đã được cập nhật.
                                            </p>
                                        )}
                                        {!checkoutSaved && (
                                            <p className="sale-button-hint">
                                                Lưu thay đổi trước khi chọn phương thức thanh toán.
                                            </p>
                                        )}
                                    </section>

                                    <section className="sale-payment" aria-labelledby="payment-heading">
                                        <p className="sale-step">BƯỚC 3</p>
                                        <h3 id="payment-heading">Thanh toán</h3>
                                        <div className="sale-payment__actions">
                                            <button
                                                type="button"
                                                className="sale-button sale-button--primary"
                                                disabled={confirming || creatingVnpay || remainingSeconds <= 0 || !checkoutSaved}
                                                onClick={handleConfirmCash}
                                            >
                                                {confirming ? 'Đang xác nhận...' : 'Tiền mặt'}
                                            </button>
                                            <button
                                                type="button"
                                                className="sale-button sale-button--secondary"
                                                disabled={confirming || creatingVnpay || remainingSeconds <= 0 || !checkoutSaved}
                                                onClick={handleCreateVnpayPayment}
                                            >
                                                {creatingVnpay ? 'Đang tạo...' : 'VNPAY'}
                                            </button>
                                        </div>

                                        {!checkoutSaved && (
                                            <p className="sale-button-hint">
                                                Hoàn tất lưu đơn để bật thanh toán.
                                            </p>
                                        )}

                                        {paymentUrl && (
                                            <div className="sale-payment-link">
                                                <strong>Đã tạo yêu cầu VNPAY</strong>
                                                <p>Mở trang thanh toán cho khách. Đơn sẽ tự kiểm tra trạng thái mỗi 5 giây.</p>
                                                <a href={paymentUrl} target="_blank" rel="noopener noreferrer">
                                                    Mở trang VNPAY
                                                </a>
                                                <button
                                                    type="button"
                                                    className="sale-text-button"
                                                    disabled={checkingPayment}
                                                    onClick={handleCheckPayment}
                                                >
                                                    {checkingPayment ? 'Đang kiểm tra...' : 'Kiểm tra trạng thái'}
                                                </button>
                                            </div>
                                        )}
                                    </section>
                                </>
                            )}

                            {booking.status === 'PAID' && (
                                <section className="sale-result sale-result--success" aria-labelledby="payment-success-heading">
                                    <p className="sale-result__icon" aria-hidden="true">✓</p>
                                    <h3 id="payment-success-heading">Thanh toán thành công</h3>
                                    <p>
                                        Phương thức: {booking.paymentMethod === 'VNPAY'
                                            ? 'VNPAY'
                                            : booking.paymentMethod === 'CASH'
                                                ? 'Tiền mặt'
                                                : booking.paymentMethod || 'Đã thanh toán'}
                                    </p>
                                    <p className="sale-section-help">
                                        Mỗi vé có một mã QR riêng. Khách xuất trình mã tại cửa kiểm soát.
                                    </p>

                                    {booking.tickets?.length ? (
                                        <>
                                            <div className="sale-ticket-grid">
                                                {booking.tickets.map((ticket) => (
                                                    <TicketQr key={ticket.id} ticket={ticket} />
                                                ))}
                                            </div>

                                            <PrintableTickets
                                                booking={booking}
                                                tickets={booking.tickets}
                                                screenHidden
                                            />

                                            <div className="sale-result__actions">
                                                <button
                                                    type="button"
                                                    className="sale-button sale-button--primary sale-button--full"
                                                    disabled={printableTicketCount === 0}
                                                    onClick={handlePrintTickets}
                                                >
                                                    In {printableTicketCount} vé
                                                </button>
                                                <button
                                                    type="button"
                                                    className="sale-button sale-button--secondary sale-button--full"
                                                    onClick={handleNewSale}
                                                >
                                                    Bán đơn tiếp theo
                                                </button>
                                            </div>
                                        </>
                                    ) : (
                                        <>
                                            <p className="sale-field-error" role="alert">
                                                Đơn đã thanh toán nhưng chưa nhận được danh sách vé. Vui lòng kiểm tra lại thông tin đơn.
                                            </p>
                                            <button type="button" className="sale-button sale-button--primary sale-button--full" onClick={handleNewSale}>
                                                Bán đơn tiếp theo
                                            </button>
                                        </>
                                    )}
                                </section>
                            )}

                            {['CANCELLED', 'EXPIRED'].includes(booking.status) && (
                                <section className="sale-result sale-result--error" role="status">
                                    <h3>{booking.status === 'EXPIRED' ? 'Đơn đã hết hạn' : 'Đơn đã bị hủy'}</h3>
                                    <p>Không thể tiếp tục thanh toán đơn này. Tạo đơn mới để bán vé.</p>
                                    <button type="button" className="sale-button sale-button--primary sale-button--full" onClick={handleNewSale}>
                                        Tạo đơn bán vé mới
                                    </button>
                                </section>
                            )}
                        </>
                    )}
                </aside>
            </div>
        </main>
    )
}
