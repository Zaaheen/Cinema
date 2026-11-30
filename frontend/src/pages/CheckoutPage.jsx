import { useEffect, useRef, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { createVnpayPayment, fetchBooking, fetchMyPoints, updateCheckout } from '../api/booking'
import { fetchCombos, fetchPromotions } from '../api/catalog'
import { getErrorMessage } from '../lib/errors'
import { pointRedemptionLimit, validatePointUse } from '../lib/checkoutPoints'
import { promotionDiscountVnd, validComboQuantity } from '../lib/checkoutPricing'
import { canEditCheckout, sandboxPaymentDestination } from '../lib/paymentState'

const money = new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND', maximumFractionDigits: 0 })
const date = new Intl.DateTimeFormat('vi-VN', { dateStyle: 'full', timeStyle: 'short', timeZone: 'Asia/Ho_Chi_Minh' })

export default function CheckoutPage() {
  const { bookingId } = useParams()
  const [booking, setBooking] = useState(null)
  const [combos, setCombos] = useState([])
  const [promotions, setPromotions] = useState([])
  const [points, setPoints] = useState(null)
  const [quantities, setQuantities] = useState({})
  const [promotionId, setPromotionId] = useState('')
  const [pointsUsed, setPointsUsed] = useState('0')
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const [paying, setPaying] = useState(false)
  const [dirty, setDirty] = useState(false)
  const [now, setNow] = useState(0)
  const payingRef = useRef(false)

  useEffect(() => {
    const controller = new AbortController()
    Promise.all([
      fetchBooking(bookingId, { signal: controller.signal }),
      fetchCombos({ signal: controller.signal }),
      fetchPromotions({ signal: controller.signal }),
      fetchMyPoints({ signal: controller.signal }),
    ]).then(([order, items, offers, wallet]) => {
      setBooking(order)
      setCombos(items)
      setPromotions(offers)
      setPoints(wallet)
      setQuantities(Object.fromEntries((order.combos ?? []).map((line) => [line.comboId, line.quantity])))
      setPromotionId(order.promotionId ? String(order.promotionId) : '')
      setPointsUsed(String(order.pointsUsed ?? 0))
    }).catch((failure) => {
      if (failure.name !== 'CanceledError' && failure.name !== 'AbortError') setError(getErrorMessage(failure))
    }).finally(() => {
      if (!controller.signal.aborted) setLoading(false)
    })
    return () => controller.abort()
  }, [bookingId])

  useEffect(() => {
    const tick = () => setNow(Date.now())
    tick()
    const timer = window.setInterval(tick, 1000)
    return () => window.clearInterval(timer)
  }, [])

  const remaining = booking ? Math.max(0, Math.ceil((new Date(booking.expiresAt).getTime() - now) / 1000)) : 0
  const payable = booking?.status === 'PENDING_PAYMENT' && now > 0 && remaining > 0
  const editable = canEditCheckout(booking, now)
  const offer = promotions.find((item) => String(item.id) === promotionId)
  const ticketSubtotal = Number(booking?.subtotal ?? 0)
  const quotedDiscount = promotionDiscountVnd(ticketSubtotal, offer)
  const discount = dirty ? quotedDiscount : Number(booking?.discountAmount ?? 0)
  const comboSubtotal = dirty
    ? combos.reduce((sum, combo) => sum + Number(combo.price) * Number(quantities[combo.id] ?? 0), 0)
    : Number(booking?.comboSubtotal ?? 0)
  const availablePoints = Number(points?.availablePoints ?? 0)
  const pointLimit = pointRedemptionLimit(ticketSubtotal - discount, availablePoints, Number(points?.debtPoints ?? 0))
  const pointCheck = validatePointUse(pointsUsed, pointLimit)
  const usedPoints = pointCheck.value
  const pointsDiscount = dirty ? usedPoints * 500 : Number(booking?.pointsDiscountAmount ?? 0)
  const estimatedTotal = dirty
    ? ticketSubtotal - discount + comboSubtotal - pointsDiscount
    : Number(booking?.totalAmount ?? 0)
  const pointsValid = pointCheck.valid
  const combosValid = combos.every((combo) => validComboQuantity(quantities[combo.id] ?? 0))
  const amountValid = Number.isInteger(estimatedTotal) && estimatedTotal > 0
  const checkoutValid = pointsValid && combosValid && amountValid
  const countdown = Math.floor(remaining / 60) + ':' + String(remaining % 60).padStart(2, '0')

  const save = async () => {
    if (!editable || saving) return null
    if (!checkoutValid) {
      setError('Kiểm tra số lượng combo, điểm sử dụng và tổng tiền trước khi thanh toán.')
      return null
    }
    setSaving(true)
    setError('')
    try {
      const updated = await updateCheckout(Number(bookingId), {
        combos: combos
          .filter((combo) => Number(quantities[combo.id] ?? 0) > 0)
          .map((combo) => ({ comboId: combo.id, quantity: Number(quantities[combo.id]) })),
        promotionId: promotionId ? Number(promotionId) : null,
        pointsUsed: usedPoints,
      })
      setBooking(updated)
      setDirty(false)
      return updated
    } catch (failure) {
      setError(getErrorMessage(failure))
      return null
    } finally {
      setSaving(false)
    }
  }

  const pay = async () => {
    if (!payable || payingRef.current || !checkoutValid) return
    payingRef.current = true
    setPaying(true)
    setError('')
    try {
      if (dirty && !(await save())) {
        payingRef.current = false
        setPaying(false)
        return
      }
      const payment = await createVnpayPayment(Number(bookingId))
      setBooking((current) => ({ ...current, latestPaymentStatus: payment.status }))
      window.location.assign(sandboxPaymentDestination(payment.paymentUrl))
    } catch (failure) {
      setError(getErrorMessage(failure))
      payingRef.current = false
      setPaying(false)
    }
  }

  if (loading) return <p role="status" className="checkout-page checkout-loading">Đang tải đơn đặt vé…</p>
  if (!booking) return <section className="checkout-page checkout-loading">
    <h1>Không thể tải đơn đặt vé</h1>
    <p role="alert" className="checkout-error">{error}</p>
    <Link to="/movies">Xem lịch chiếu</Link>
  </section>

  return <div className="checkout-page">
    <div className="checkout-page__top">
      <Link className="checkout-back" to={'/booking/seats?showtimeId=' + booking.showtimeId}>Quay lại sơ đồ ghế</Link>
      <span className="checkout-page__step">Đặt vé · Thanh toán</span>
    </div>
    <header className="checkout-page__header">
      <div>
        <p className="checkout-page__eyebrow">Cinema.vn / Thanh toán</p>
        <h1>Xác nhận đơn vé</h1>
        <p>Mã đơn <span className="checkout-code">{booking.bookingCode}</span></p>
      </div>
      <p className={'checkout-hold' + (remaining <= 60 ? ' checkout-hold--urgent' : '')} aria-live="off">
        {payable ? <>Giữ ghế còn <strong>{countdown}</strong></> : 'Đơn không còn trong thời gian giữ ghế'}
      </p>
    </header>

    <div className="checkout-page__grid">
      <div className="checkout-page__main">
        <section className="checkout-panel checkout-film" aria-labelledby="checkout-film-title">
          {booking.posterUrl ? <img src={booking.posterUrl} alt={'Poster phim ' + booking.movieTitle} className="checkout-film__poster" /> : null}
          <div className="checkout-film__details">
            <p className="checkout-panel__eyebrow">Suất chiếu của bạn</p>
            <h2 id="checkout-film-title">{booking.movieTitle}</h2>
            <p>{date.format(new Date(booking.startsAt))}</p>
            <div className="checkout-film__facts">
              <span>Phòng {booking.roomName}</span>
              <span>Ghế {booking.seats.map((seat) => seat.label).join(', ')}</span>
            </div>
          </div>
        </section>

        <section className="checkout-panel" aria-labelledby="checkout-combos-title">
          <div className="checkout-panel__heading">
            <div>
              <h2 id="checkout-combos-title">Combo và nước</h2>
              <p>Chọn tối đa 10 phần cho mỗi loại</p>
            </div>
            {comboSubtotal > 0 ? <span className="checkout-panel__amount">{money.format(comboSubtotal)}</span> : null}
          </div>
          {combos.length === 0
            ? <p className="checkout-empty">Hiện chưa có combo đang bán</p>
            : <div className="checkout-combos">
              {combos.map((combo) => <label key={combo.id} className="checkout-combo">
                <span className="checkout-combo__info">
                  <strong>{combo.name}</strong>
                  {combo.description ? <span className="checkout-combo__description">{combo.description}</span> : null}
                  <span className="checkout-combo__price">{money.format(combo.price)} / phần</span>
                </span>
                <span className="checkout-combo__control">
                  <span>Số lượng</span>
                  <input
                    type="number"
                    inputMode="numeric"
                    min="0"
                    max="10"
                    step="1"
                    disabled={!editable || paying}
                    aria-label={'Số lượng ' + combo.name}
                    aria-invalid={!combosValid}
                    value={quantities[combo.id] ?? 0}
                    onChange={(event) => {
                      setQuantities((old) => ({ ...old, [combo.id]: event.target.value }))
                      setDirty(true)
                      setError('')
                    }}
                  />
                </span>
              </label>)}
            </div>}
          {!combosValid ? <p className="checkout-field-error">Mỗi loại cần số lượng nguyên từ 0 đến 10</p> : null}
        </section>

        <section className="checkout-panel" aria-labelledby="checkout-benefits-title">
          <div className="checkout-panel__heading">
            <div>
              <h2 id="checkout-benefits-title">Ưu đãi và điểm</h2>
              <p>Chỉ áp dụng cho tiền vé, không giảm combo</p>
            </div>
          </div>
          <div className="checkout-benefits">
            <label className="checkout-field">
              <span>Khuyến mãi</span>
              <select
                disabled={!editable || paying}
                value={promotionId}
                onChange={(event) => { setPromotionId(event.target.value); setDirty(true); setError('') }}
              >
                <option value="">Không áp dụng</option>
                {promotions.map((item) => <option key={item.id} value={item.id}>{item.title}</option>)}
              </select>
            </label>
            <label className="checkout-field">
              <span>Dùng điểm <small>1 điểm = 500đ</small></span>
              <input
                type="text"
                inputMode="numeric"
                pattern="[0-9]*"
                disabled={!editable || paying || Number(points?.debtPoints) > 0}
                value={pointsUsed}
                aria-invalid={!pointsValid}
                aria-describedby={!pointsValid && Number(points?.debtPoints) === 0 ? 'checkout-point-hint checkout-point-error' : 'checkout-point-hint'}
                onChange={(event) => { setPointsUsed(event.target.value); setDirty(true); setError('') }}
              />
            </label>
          </div>
          <p id="checkout-point-hint" className="checkout-field__hint">
            Khả dụng {availablePoints} điểm · Dùng tối đa {pointLimit} điểm cho đơn này
          </p>
          {Number(points?.debtPoints) > 0 ? <p className="checkout-field-error">Bạn đang có {points.debtPoints} điểm nợ cần đối soát nên chưa thể dùng điểm</p> : null}
          {!pointsValid && Number(points?.debtPoints) === 0 ? <p id="checkout-point-error" role="alert" className="checkout-field-error">{pointCheck.message}</p> : null}
          {pointsValid && usedPoints > 0 ? <p className="checkout-field__hint">{usedPoints} điểm giảm {money.format(usedPoints * 500)} tiền vé.</p> : null}
          <p className="checkout-panel__save-note">Lựa chọn được lưu khi bạn bấm thanh toán.</p>
        </section>
      </div>

      <aside className="checkout-summary" aria-labelledby="checkout-summary-title">
        <div className="checkout-summary__heading">
          <p className="checkout-panel__eyebrow">Chi tiết thanh toán</p>
          <h2 id="checkout-summary-title">Tóm tắt đơn</h2>
        </div>
        <dl className="checkout-summary__lines">
          {booking.seats.map((seat) => <div key={seat.id}>
            <dt>Ghế {seat.label}</dt>
            <dd>{money.format(seat.unitPrice)}</dd>
          </div>)}
          <div><dt>Giảm tiền vé</dt><dd>−{money.format(discount)}</dd></div>
          <div><dt>Combo và nước</dt><dd>{money.format(comboSubtotal)}</dd></div>
          <div><dt>Dùng điểm</dt><dd>{pointsValid ? '−' + money.format(pointsDiscount) : 'Chưa hợp lệ'}</dd></div>
        </dl>
        <div className="checkout-summary__total">
          <span>{dirty ? 'Tổng dự tính' : 'Tổng thanh toán'}</span>
          <output>{checkoutValid ? money.format(estimatedTotal) : 'Chưa hợp lệ'}</output>
        </div>
        <p className="checkout-summary__note">
          {dirty ? 'Các lựa chọn mới sẽ được lưu trước khi chuyển sang VNPAY.' : 'Tổng tiền này đã được máy chủ xác nhận.'}
        </p>
        {error ? <p role="alert" className="checkout-error">{error}</p> : null}
        <button type="button" onClick={pay} disabled={!payable || paying || saving || !checkoutValid} className="checkout-button checkout-button--primary">
          {paying ? 'Đang chuyển đến VNPAY…' : dirty ? 'Lưu và thanh toán qua VNPAY' : 'Thanh toán qua VNPAY'}
        </button>
        <p className="checkout-summary__footnote">Vé được phát hành sau khi Cinema xác minh thanh toán với VNPAY</p>
      </aside>
    </div>
  </div>
}
