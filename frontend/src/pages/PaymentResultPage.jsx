import { useEffect, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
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
  if (!validId) return <section className="mx-auto max-w-3xl px-4 py-10"><h1 className="text-2xl font-bold">Không thể xác minh giao dịch</h1><p role="alert" className="mt-3 text-error">Liên kết kết quả không hợp lệ. Hãy kiểm tra lịch sử đặt vé trong tài khoản.</p><Link to="/member" className="mt-5 inline-block text-primary underline">Về tài khoản</Link></section>
  const viewState = paymentViewState(payment, tickets.length)
  const fulfilled = viewState === 'SUCCESS'
  const reconciliation = viewState === 'RECONCILIATION'
  const additionalCharge = reconciliation && payment?.bookingStatus === 'PAID'
  const failed = ['FAILED', 'CANCELLED', 'EXPIRED'].includes(payment?.status)
  const title = fulfilled ? 'Thanh toán thành công' : additionalCharge ? 'Khoản thanh toán thêm cần đối soát' : reconciliation ? 'Đã thanh toán, đơn cần xử lý' : failed ? payment.status === 'CANCELLED' ? 'Giao dịch đã hủy' : payment.status === 'EXPIRED' ? 'Giao dịch đã hết hạn' : 'Thanh toán không thành công' : 'Đang xác minh thanh toán'
  const canRetry = canRetryPayment(payment, now)
  return <div className="mx-auto max-w-3xl px-4 py-8 sm:px-6 lg:py-12"><p className="font-label-sm text-primary">VNPAY Sandbox</p><h1 className="mt-2 font-display-lg text-3xl font-bold">{title}</h1><p role="status" className="mt-3 text-on-surface-variant">{fulfilled ? 'Vé đã được phát hành từ hệ thống Cinema.' : additionalCharge ? 'Booking đã thanh toán trước đó. Khoản thanh toán thêm cần Cinema đối soát thủ công; xem vé trong lịch sử đặt vé.' : reconciliation ? 'VNPAY đã ghi nhận khoản thanh toán. Cinema cần đối soát trước khi xử lý đơn; hiện chưa có vé hợp lệ.' : failed ? 'Bạn có thể thử lại nếu thời gian giữ ghế còn hiệu lực.' : timedOut ? 'Chưa nhận được xác nhận cuối cùng. Hãy kiểm tra lại trạng thái sau ít phút.' : 'Đang đợi xác nhận từ máy chủ VNPAY. Trang này tự cập nhật trong tối đa 30 giây.'}</p>{error ? <p role="alert" className="mt-5 rounded-lg bg-error-container/20 p-4 text-error">{error}</p> : null}<div className="mt-7 rounded-2xl border border-surface-container-high bg-surface-container-low p-6"><dl className="grid gap-4 text-sm sm:grid-cols-2"><Info label="Mã booking" value={payment?.bookingCode} /><Info label="Mã giao dịch VNPAY" value={payment?.transactionNo} /><Info label="Tổng tiền" value={payment ? money.format(payment.amount) : null} /><Info label="Thời gian thanh toán" value={payment?.paidAt ? date.format(new Date(payment.paidAt)) : null} /><Info label="Phim" value={booking?.movieTitle} /><Info label="Ghế" value={booking?.seats.map((seat) => seat.label).join(', ')} /></dl>{(fulfilled || (additionalCharge && tickets.length > 0)) ? <div className="mt-6 border-t border-surface-container-high pt-5"><h2 className="font-headline-md font-bold">Vé đã phát hành</h2><ul className="mt-3 space-y-2">{tickets.map((ticket) => <li key={ticket.id} className="rounded-lg bg-surface-container p-3">Ghế {ticket.seatLabel} · {ticket.ticketCode}</li>)}</ul></div> : null}</div><div className="mt-6 flex flex-wrap gap-3">{(viewState === 'PENDING' || timedOut || error) ? <button type="button" onClick={refresh} className="min-h-11 rounded-xl border border-primary px-5 py-3 font-bold text-primary">Kiểm tra lại trạng thái</button> : null}{canRetry ? <Link className="inline-flex min-h-11 items-center rounded-xl bg-primary-container px-5 py-3 font-bold text-on-primary" to={`/checkout/${payment.bookingId}`}>Thanh toán lại</Link> : null}<Link className="inline-flex min-h-11 items-center rounded-xl border border-surface-container-highest px-5 py-3 font-bold" to="/member">Về tài khoản</Link><Link className="inline-flex min-h-11 items-center rounded-xl border border-surface-container-highest px-5 py-3 font-bold" to="/">Về trang chủ</Link></div></div>
}

function Info({ label, value }) { return <div><dt className="text-on-surface-variant">{label}</dt><dd className="mt-1 break-words font-semibold">{value || 'Đang cập nhật'}</dd></div> }
