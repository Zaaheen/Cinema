import CinemaSeatMap from '../../components/CinemaSeatMap'
import '../../styles/christmas-staff.css'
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

const availabilityLabels = {
    AVAILABLE: 'Còn trống',
    HELD: 'Đang được giữ',
    SOLD: 'Đã bán',
    UNAVAILABLE: 'Không khả dụng',
    NOT_FOR_SALE: 'Chưa mở bán',
    OWN_HELD: 'Đang được giữ',
}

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
        <div
            style={{
                border: '1px solid #d1d5db',
                borderRadius: 12,
                padding: 16,
                textAlign: 'center',
                background: '#fff',
                width: '100%',
                maxWidth: 280,
            }}
        >
            <h4 style={{ marginTop: 0 }}>
                Vé {ticket.seatLabel}
            </h4>

            {qrImage ? (
                <img
                    src={qrImage}
                    alt={`QR vé ${ticket.ticketCode}`}
                    style={{
                        display: 'block',
                        width: 220,
                        maxWidth: '100%',
                        height: 'auto',
                        margin: '0 auto',
                    }}
                />
            ) : (
                <p>{qrError || 'Đang tạo mã QR...'}</p>
            )}

            <p style={{ fontWeight: 700, wordBreak: 'break-all' }}>
                {ticket.ticketCode}
            </p>

            <p>
                Trạng thái:{' '}
                <strong
                    style={{
                        color: ticket.status === 'CHECKED_IN'
                            ? '#16a34a'
                            : '#2563eb',
                    }}
                >
                    {ticket.status === 'CHECKED_IN'
                        ? 'Đã sử dụng'
                        : ticket.status === 'ISSUED'
                            ? 'Chưa sử dụng'
                            : ticket.status}
                </strong>
            </p>
        </div>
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

    if (loading) {
        return (
            <main className="page-container">
                Đang tải sơ đồ ghế...
            </main>
        )
    }

    if (!seatMap) {
        return (
            <main className="page-container">
                <p>{error || 'Không tải được sơ đồ ghế.'}</p>
                <button type="button" onClick={loadSeatMap}>
                    Thử tải lại
                </button>
            </main>
        )
    }

    return (
        <main
            className="page-container staff-christmas"
            style={{ paddingBottom: 40 }}
        >
            <h1 className="staff-christmas__title">Bán vé tại quầy</h1>

            <section style={{ marginBottom: 20 }}>
                <h2>{seatMap.showtime.movieTitle}</h2>
                <p>Phòng chiếu: {seatMap.showtime.roomName}</p>
                <p>
                    Suất chiếu:{' '}
                    {new Date(seatMap.showtime.startsAt).toLocaleString(
                        'vi-VN',
                        { timeZone: 'Asia/Ho_Chi_Minh' }
                    )}
                </p>
                <p>
                    Trạng thái bán vé:{' '}
                    {seatMap.salesOpen ? 'Đang mở bán' : 'Đã đóng bán'}
                </p>
            </section>

            {error && (
                <p
                    role="alert"
                    style={{
                        color: '#dc2626',
                        background: '#fef2f2',
                        padding: 12,
                        borderRadius: 8,
                    }}
                >
                    {error}
                </p>
            )}


            <section className="staff-christmas__panel">
                <h3>Sơ đồ ghế phòng chiếu</h3>

                <p style={{ color: '#c8b9bb', marginBottom: 16 }}>
                    Chọn ghế cho khách hàng tại quầy
                </p>

                <CinemaSeatMap
                    seats={seats}
                    selectedSeatIds={selectedSeatIds}
                    onToggleSeat={toggleSeat}
                    disabled={!seatMap.salesOpen || Boolean(booking)}
                />
            </section>

            {!booking && (
                <section
                    style={{
                        padding: 20,
                        border: '1px solid #d1d5db',
                        borderRadius: 12,
                    }}
                >
                    <h3>Thông tin bán vé</h3>
                    <div
                        style={{
                            padding: 16,
                            marginBottom: 20,
                            border: '1px solid #d6b36a',
                            borderRadius: 12,
                        }}
                    >
                        <h4>Tìm hội viên</h4>

                        <p>
                            Nhập số điện thoại, email hoặc mã hội viên để tra cứu.
                        </p>

                        <div
                            style={{
                                display: 'flex',
                                flexWrap: 'wrap',
                                gap: 8,
                                marginTop: 10,
                            }}
                        >
                            <input
                                type="text"
                                value={memberKeyword}
                                onChange={(event) => setMemberKeyword(event.target.value)}
                                placeholder="Nhập thông tin hội viên"
                                style={{
                                    padding: 10,
                                    minWidth: 240,
                                    flex: 1,
                                }}
                            />

                            <button
                                type="button"
                                disabled={lookingUpMember}
                                onClick={handleLookupMember}
                            >
                                {lookingUpMember ? 'Đang tìm...' : 'Tìm hội viên'}
                            </button>
                        </div>

                        {memberError && (
                            <p role="alert" style={{ color: '#dc2626', marginTop: 10 }}>
                                {memberError}
                            </p>
                        )}

                        {member && (
                            <div
                                style={{
                                    marginTop: 14,
                                    padding: 14,
                                    borderRadius: 8,
                                    background: '#ecfdf5',
                                    color: '#14532d',
                                }}
                            >
                                <strong>Đã tìm thấy hội viên</strong>
                                <p>Họ tên: {member.fullName}</p>
                                <p>Mã hội viên: {member.memberCode}</p>
                                <p>Số điện thoại: {member.phone || 'Chưa cập nhật'}</p>
                                <p>
                                    Điểm hiện có:{' '}
                                    {Number(member.availablePoints || 0).toLocaleString('vi-VN')}
                                </p>

                                <button
                                    type="button"
                                    onClick={() => {
                                        setMember(null)
                                        setMemberKeyword('')
                                        setMemberError('')
                                        setCustomerContact('')
                                        setPointsUsed(0)
                                    }}
                                >
                                    Bỏ chọn hội viên
                                </button>
                            </div>
                        )}
                    </div>

                    <label htmlFor="customerContact">
                        Số điện thoại hoặc email khách hàng (không bắt buộc)
                    </label>

                    <input
                        id="customerContact"
                        type="text"
                        value={customerContact}
                        onChange={(event) =>
                            setCustomerContact(event.target.value)
                        }
                        placeholder="Nhập số điện thoại hoặc email"
                        style={{
                            display: 'block',
                            width: '100%',
                            maxWidth: 420,
                            padding: 10,
                            margin: '8px 0 16px',
                        }}
                    />

                    <p>Số ghế đang chọn: {selectedSeatIds.length}</p>
                    <p>
                        Tiền vé tạm tính: {currency.format(estimatedTotal)}
                    </p>

                    <button
                        type="button"
                        className="staff-christmas__button staff-christmas__button--hold"
                        disabled={
                            submitting ||
                            selectedSeatIds.length === 0 ||
                            !seatMap.salesOpen
                        }
                        onClick={handleCreateHold}
                    >
                        {submitting
                            ? 'Đang giữ ghế...'
                            : 'Giữ ghế trong 5 phút'}
                    </button>
                </section>
            )}

            {booking && (
                <section
                    style={{
                        padding: 20,
                        border: '1px solid #d1d5db',
                        borderRadius: 12,
                        marginTop: 20,
                    }}
                >
                    <h3>Thông tin đơn bán vé</h3>

                    <p>Mã đơn: {booking.bookingCode}</p>
                    <p>Trạng thái: {booking.status}</p>

                    <p>
                        Ghế:{' '}
                        {booking.seats?.map((seat) => seat.label).join(', ')}
                    </p>

                    <p>
                        Tổng tiền: {currency.format(booking.totalAmount || 0)}
                    </p>

                    {booking.status === 'PENDING_PAYMENT' && (
                        <>
                            <div
                                style={{
                                    padding: 18,
                                    marginBottom: 20,
                                    border: '1px solid #d6b36a',
                                    borderRadius: 12,
                                }}
                            >
                                <h3>Combo bắp nước</h3>

                                {combos.filter((combo) => combo.active).length === 0 && (
                                    <p>Hiện chưa có combo đang hoạt động.</p>
                                )}

                                {combos
                                    .filter((combo) => combo.active)
                                    .map((combo) => (
                                        <div
                                            key={combo.id}
                                            style={{
                                                display: 'flex',
                                                alignItems: 'center',
                                                justifyContent: 'space-between',
                                                gap: 12,
                                                padding: '12px 0',
                                                borderBottom: '1px solid #e5e7eb',
                                            }}
                                        >
                                            <div>
                                                <strong>{combo.name}</strong>
                                                <p>{combo.description}</p>
                                                <p>{currency.format(combo.price)}</p>
                                            </div>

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
                                                style={{
                                                    width: 75,
                                                    padding: 8,
                                                    color: '#24151b',
                                                    backgroundColor: '#ffffff',
                                                    border: '1px solid #d6b36a',
                                                    borderRadius: 6,
                                                    fontSize: 15,
                                                    fontWeight: 600,
                                                }}
                                            />
                                        </div>
                                    ))}

                                <h3 style={{ marginTop: 20 }}>Khuyến mãi</h3>

                                <select
                                    value={promotionId}
                                    onChange={(event) => {
                                        setPromotionId(event.target.value)
                                        setCheckoutSaved(false)
                                    }}
                                    style={{
                                        width: '100%',
                                        maxWidth: 420,
                                        padding: 10,
                                        color: '#24151b',
                                        backgroundColor: '#ffffff',
                                        border: '1px solid #d6b36a',
                                        borderRadius: 6,
                                        fontSize: 14,
                                    }}
                                >
                                    <option
                                        value=""
                                        style={{
                                            color: '#24151b',
                                            backgroundColor: '#ffffff',
                                        }}
                                    >
                                        Không sử dụng khuyến mãi
                                    </option>

                                    {promotions.map((promotion) => (
                                        <option
                                            key={promotion.id}
                                            value={promotion.id}
                                            style={{
                                                color: '#24151b',
                                                backgroundColor: '#ffffff',
                                            }}
                                        >
                                            {promotion.title}
                                        </option>
                                    ))}
                                </select>

                                <h3 style={{ marginTop: 20 }}>Sử dụng điểm hội viên</h3>

                                <p>
                                    Điểm hiện có: {Number(member?.availablePoints || 0).toLocaleString('vi-VN')}
                                </p>

                                <input
                                    type="number"
                                    min="0"
                                    max={Number(member?.availablePoints || 0)}
                                    disabled={!member}
                                    value={pointsUsed}
                                    onChange={(event) => {
                                        setPointsUsed(Math.max(0, Number(event.target.value) || 0))
                                        setCheckoutSaved(false)
                                    }}
                                    style={{
                                        width: 180,
                                        padding: 10,
                                        color: '#24151b',
                                        backgroundColor: '#ffffff',
                                        border: '1px solid #d6b36a',
                                        borderRadius: 6,
                                        fontSize: 15,
                                        fontWeight: 600,
                                    }}
                                />

                                {!member && (
                                    <p style={{ color: '#a16207' }}>
                                        Cần tìm hội viên trước khi sử dụng điểm.
                                    </p>
                                )}

                                <div style={{ marginTop: 20 }}>
                                    <button
                                        type="button"
                                        className="staff-christmas__button staff-christmas__button--save"
                                        disabled={checkoutLoading || remainingSeconds <= 0}
                                        onClick={handleSaveCheckout}
                                        >
                                        {checkoutLoading
                                            ? 'Đang cập nhật...'
                                            : 'Lưu combo, khuyến mãi và điểm'}
                                    </button>

                                    {checkoutSaved && (
                                        <p style={{ color: '#16a34a', marginTop: 10 }}>
                                            Đã cập nhật thông tin đơn hàng.
                                        </p>
                                    )}
                                </div>
                            </div>
                            <p>
                                Thời gian giữ ghế còn lại:{' '}
                                <strong>
                                    {Math.floor(remainingSeconds / 60)}:
                                    {String(remainingSeconds % 60).padStart(
                                        2,
                                        '0'
                                    )}
                                </strong>
                            </p>

                            <h3>Chọn phương thức thanh toán</h3>

                            <div
                                style={{
                                    display: 'flex',
                                    flexWrap: 'wrap',
                                    gap: 12,
                                    marginTop: 16,
                                }}
                            >
                                <button
                                    type="button"
                                    className="staff-christmas__button staff-christmas__button--cash"
                                    disabled={
                                        confirming ||
                                        creatingVnpay ||
                                        remainingSeconds <= 0 ||
                                        !checkoutSaved
                                    }
                                    onClick={handleConfirmCash}
                                >
                                    {confirming
                                        ? 'Đang xác nhận...'
                                        : 'Thanh toán tiền mặt (CASH)'}
                                </button>

                                <button
                                    type="button"
                                    className="staff-christmas__button staff-christmas__button--vnpay"
                                    disabled={
                                        confirming ||
                                        creatingVnpay ||
                                        remainingSeconds <= 0 ||
                                        !checkoutSaved
                                    }
                                    onClick={handleCreateVnpayPayment}
                                >
                                    {creatingVnpay
                                        ? 'Đang tạo thanh toán...'
                                        : 'Thanh toán online (VNPAY)'}
                                </button>
                            </div>

                            {paymentUrl && (
                                <div
                                    style={{
                                        marginTop: 20,
                                        padding: 16,
                                        border: '1px solid #93c5fd',
                                        borderRadius: 10,
                                        background: '#eff6ff',
                                    }}
                                >
                                    <h3>Đã tạo yêu cầu thanh toán VNPAY</h3>

                                    <p>
                                        Mở trang VNPAY ở tab mới để khách
                                        thực hiện thanh toán. Giữ tab bán vé
                                        này để theo dõi kết quả.
                                    </p>

                                    <a
                                        href={paymentUrl}
                                        target="_blank"
                                        rel="noopener noreferrer"
                                        style={{
                                            display: 'inline-block',
                                            padding: '12px 18px',
                                            background: '#2563eb',
                                            color: '#fff',
                                            borderRadius: 8,
                                            textDecoration: 'none',
                                            fontWeight: 700,
                                        }}
                                    >
                                        Mở trang thanh toán VNPAY
                                    </a>

                                    <p style={{ marginTop: 14 }}>
                                        Trang này sẽ tự động kiểm tra trạng
                                        thái đơn mỗi 5 giây.
                                    </p>

                                    <button
                                        type="button"
                                        disabled={checkingPayment}
                                        onClick={handleCheckPayment}
                                    >
                                        {checkingPayment
                                            ? 'Đang kiểm tra...'
                                            : 'Kiểm tra trạng thái thanh toán'}
                                    </button>
                                </div>
                            )}
                        </>
                    )}

                    {booking.status === 'PAID' && (
                        <div>
                            <h3 style={{ color: '#16a34a' }}>
                                Thanh toán thành công
                            </h3>

                            <p>
                                Phương thức thanh toán:{' '}
                                {booking.paymentMethod === 'VNPAY'
                                    ? 'VNPAY'
                                    : booking.paymentMethod === 'CASH'
                                        ? 'Tiền mặt'
                                        : booking.paymentMethod || 'Đã thanh toán'}
                            </p>

                            <h3>Vé đã phát hành - Mã QR</h3>

                            <p>
                                Mỗi vé có một mã QR riêng. Khách xuất trình
                                mã QR này tại cửa kiểm soát.
                            </p>

                            <div
                                style={{
                                    display: 'flex',
                                    flexWrap: 'wrap',
                                    gap: 16,
                                    marginTop: 16,
                                }}
                            >
                                {booking.tickets?.map((ticket) => (
                                    <TicketQr
                                        key={ticket.id}
                                        ticket={ticket}
                                    />
                                ))}
                            </div>

                            {(!booking.tickets ||
                                booking.tickets.length === 0) && (
                                <p style={{ color: '#dc2626' }}>
                                    Đơn đã thanh toán nhưng chưa nhận được
                                    danh sách vé. Vui lòng kiểm tra lại thông
                                    tin đơn.
                                </p>
                            )}

                            <button
                                type="button"
                                onClick={handleNewSale}
                                style={{ marginTop: 20 }}
                            >
                                Bán đơn tiếp theo
                            </button>
                        </div>
                    )}

                    {['CANCELLED', 'EXPIRED'].includes(booking.status) && (
                        <div style={{ marginTop: 16 }}>
                            <p style={{ color: '#dc2626' }}>
                                Đơn hàng đã {booking.status === 'EXPIRED'
                                ? 'hết hạn'
                                : 'bị hủy'}.
                                Không thể tiếp tục thanh toán đơn này.
                            </p>

                            <button
                                type="button"
                                onClick={handleNewSale}
                            >
                                Tạo đơn bán vé mới
                            </button>
                        </div>
                    )}
                </section>
            )}
        </main>
    )
}
