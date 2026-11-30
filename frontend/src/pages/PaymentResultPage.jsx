import { useEffect, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { TicketQr } from '../components/TicketQr'
import { fetchBooking, fetchBookingTickets, fetchPayment } from '../api/booking'
import { getErrorMessage } from '../lib/errors'
import { canRetryPayment, paymentViewState } from '../lib/paymentState'

const money = new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND', maximumFractionDigits: 0 })
const date = new Intl.DateTimeFormat('vi-VN', { dateStyle: 'medium', timeStyle: 'short', timeZone: 'Asia/Ho_Chi_Minh' })
const terminal = new Set(['SUCCESS', 'FAILED', 'CANCELLED', 'EXPIRED', 'RECONCILIATION_REQUIRED'])

export default function PaymentResultPage() {
  const [params] = useSearchParams()
  const paymentId = params.get('paymentId')
  const validId = paymentId && /^[1-9]\d*$/.test(paymentId)
  const [payment, setPayment] = useState(null)
  const [booking, setBooking] = useState(null)
  const [tickets, setTickets] = useState([])
  const [error, setError] = useState('')
  const [timedOut, setTimedOut] = useState(false)
  const [retry, setRetry] = useState(0)
  const [now, setNow] = useState(0)

  useEffect(() => { const tick = () => setNow(Date.now()); tick(); const timer = window.setInterval(tick, 1000); return () => window.clearInterval(timer) }, [])

  useEffect(() => {
    if (!validId) return undefined
    const controller = new AbortController()
    let inFlight = false
    let stopped = false
    let detailsLoaded = false
    const check = async () => {
      if (inFlight || stopped) return
      inFlight = true
      try {
        const current = await fetchPayment(paymentId, { signal: controller.signal })
        if (stopped) return
        setPayment(current)
        setError('')
        const settled = terminal.has(current.status)
        if (settled) {
          stopped = true
          window.clearInterval(interval)
          window.clearTimeout(timeout)
        }
        if (!detailsLoaded || settled) {
          const details = await fetchBooking(current.bookingId, { signal: controller.signal })
          if (!controller.signal.aborted) setBooking(details)
          detailsLoaded = true
        }
        if (settled && current.bookingStatus === 'PAID') {
          const issued = await fetchBookingTickets(current.bookingId, { signal: controller.signal })
          if (!controller.signal.aborted) setTickets(issued)
        }
      } catch (failure) {
        if (!controller.signal.aborted) setError(getErrorMessage(failure))
      } finally { inFlight = false }
    }
    const interval = window.setInterval(check, 3000)
    const timeout = window.setTimeout(() => { stopped = true; window.clearInterval(interval); setTimedOut(true) }, 30000)
    check()
    return () => { stopped = true; window.clearInterval(interval); window.clearTimeout(timeout); controller.abort() }
  }, [paymentId, validId, retry])

  const refresh = () => { setTimedOut(false); setError(''); setRetry((value) => value + 1) }
  if (!validId) return <section className="payment-result payment-result--empty"><h1>Không thể xác minh giao dịch</h1><p role="alert">Liên kết kết quả không hợp lệ. Hãy kiểm tra lịch sử đặt vé trong tài khoản.</p><Link to="/member">Về tài khoản</Link></section>
  const viewState = paymentViewState(payment, tickets.length)
  const fulfilled = viewState === 'SUCCESS'
  const reconciliation = viewState === 'RECONCILIATION'
  const additionalCharge = reconciliation && payment?.bookingStatus === 'PAID'
  const failed = ['FAILED', 'CANCELLED', 'EXPIRED'].includes(payment?.status)
  const title = fulfilled ? 'Thanh toán thành công' : additionalCharge ? 'Khoản thanh toán thêm cần đối soát' : reconciliation ? 'Đã thanh toán, đơn cần xử lý' : failed ? payment.status === 'CANCELLED' ? 'Giao dịch đã hủy' : payment.status === 'EXPIRED' ? 'Giao dịch đã hết hạn' : 'Thanh toán không thành công' : 'Đang xác minh thanh toán'
  const canRetry = canRetryPayment(payment, now)
  const message = fulfilled ? 'Vé đã được phát hành từ hệ thống Cinema.' : additionalCharge ? 'Booking đã thanh toán trước đó. Khoản thanh toán thêm cần Cinema đối soát thủ công; xem vé trong lịch sử đặt vé.' : reconciliation ? 'VNPAY đã ghi nhận khoản thanh toán. Cinema cần đối soát trước khi xử lý đơn; hiện chưa có vé hợp lệ.' : failed ? 'Bạn có thể thử lại nếu thời gian giữ ghế còn hiệu lực.' : timedOut ? 'Chưa nhận được xác nhận cuối cùng. Hãy kiểm tra lại trạng thái sau ít phút.' : 'Đang đợi xác nhận từ máy chủ VNPAY. Trang này tự cập nhật trong tối đa 30 giây.'
  return <main className="payment-result">
    <div className={'payment-result__status payment-result__status--' + (fulfilled ? 'success' : failed ? 'failed' : 'pending')}>
      <span className="payment-result__symbol" aria-hidden="true">{fulfilled ? '✓' : failed ? '×' : '·'}</span>
      <div>
        <p className="payment-result__eyebrow">Kết quả thanh toán · VNPAY Sandbox</p>
        <h1>{title}</h1>
        <p role="status">{message}</p>
      </div>
    </div>
    {error ? <p role="alert" className="payment-result__error">{error}</p> : null}
    <section className="payment-receipt" aria-label="Chi tiết giao dịch">
      <div className="payment-receipt__head">
        <div><span>Đơn đặt vé</span><strong>{payment?.bookingCode || 'Đang cập nhật'}</strong></div>
        <div className="payment-receipt__amount"><span>Số tiền thanh toán</span><strong>{payment ? money.format(payment.amount) : 'Đang cập nhật'}</strong></div>
      </div>
      <div className="payment-receipt__body">
        {booking ? <div className="payment-receipt__film"><p>Suất chiếu</p><h2>{booking.movieTitle}</h2>{booking.startsAt ? <span>{date.format(new Date(booking.startsAt))}</span> : null}<span>Ghế {booking.seats?.map((seat) => seat.label).join(', ')}</span></div> : null}
        <dl className="payment-receipt__details"><Info label="Mã giao dịch VNPAY" value={payment?.transactionNo} /><Info label="Thời gian thanh toán" value={payment?.paidAt ? date.format(new Date(payment.paidAt)) : null} /></dl>
      </div>
      {(fulfilled || (additionalCharge && tickets.length > 0)) ? <div className="payment-receipt__tickets"><h2>Vé đã phát hành <span>{tickets.length}</span></h2><ul>{tickets.map((ticket) => <li className="payment-receipt__ticket-qr-item" key={ticket.id}><TicketQr ticket={ticket} /></li>)}</ul></div> : null}
    </section>
    <nav className="payment-result__actions" aria-label="Sau thanh toán">
      {(viewState === 'PENDING' || timedOut || error) ? <button type="button" onClick={refresh}>Kiểm tra lại trạng thái</button> : null}
      {canRetry ? <Link className="payment-result__primary" to={`/checkout/${payment.bookingId}`}>Thanh toán lại</Link> : null}
      <Link className={fulfilled ? 'payment-result__primary' : ''} to="/member">Về tài khoản</Link>
      <Link to="/">Về trang chủ</Link>
    </nav>
  </main>
}

function Info({ label, value }) { return <div><dt>{label}</dt><dd>{value || 'Đang cập nhật'}</dd></div> }
