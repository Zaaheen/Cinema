import { useEffect, useRef, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { createVnpayPayment, fetchBooking } from '../api/booking'
import { getErrorMessage } from '../lib/errors'
import { sandboxPaymentDestination } from '../lib/paymentState'

const money = new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND', maximumFractionDigits: 0 })
const date = new Intl.DateTimeFormat('vi-VN', { dateStyle: 'full', timeStyle: 'short', timeZone: 'Asia/Ho_Chi_Minh' })

export default function CheckoutPage() {
  const { bookingId } = useParams()
  const [booking, setBooking] = useState(null)
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(true)
  const [paying, setPaying] = useState(false)
  const [now, setNow] = useState(0)
  const payingRef = useRef(false)

  useEffect(() => {
    const controller = new AbortController()
    fetchBooking(bookingId, { signal: controller.signal }).then(setBooking).catch((failure) => {
      if (failure.name !== 'CanceledError' && failure.name !== 'AbortError') setError(getErrorMessage(failure))
    }).finally(() => { if (!controller.signal.aborted) setLoading(false) })
    return () => controller.abort()
  }, [bookingId])
  useEffect(() => { const tick = () => setNow(Date.now()); tick(); const timer = window.setInterval(tick, 1000); return () => window.clearInterval(timer) }, [])

  const remaining = booking ? Math.max(0, Math.ceil((new Date(booking.expiresAt).getTime() - now) / 1000)) : 0
  const payable = booking?.status === 'PENDING_PAYMENT' && now > 0 && remaining > 0
  const pay = async () => {
    if (!payable || payingRef.current) return
    payingRef.current = true
    setPaying(true)
    setError('')
    try {
      const payment = await createVnpayPayment(Number(bookingId))
      window.location.assign(sandboxPaymentDestination(payment.paymentUrl))
    } catch (failure) {
      setError(getErrorMessage(failure))
      payingRef.current = false
      setPaying(false)
    }
  }

  if (loading) return <p role="status" className="mx-auto max-w-6xl p-6">Đang tải đơn đặt vé…</p>
  if (!booking) return <section className="mx-auto max-w-6xl p-6"><h1 className="text-2xl font-bold">Không thể tải đơn đặt vé</h1><p role="alert" className="mt-3 text-error">{error}</p><Link className="mt-5 inline-block text-primary underline" to="/movies">Xem lịch chiếu</Link></section>
  return <main className="mx-auto max-w-6xl px-4 py-8 sm:px-6 lg:py-12"><Link className="text-primary underline" to={`/booking/seats?showtimeId=${booking.showtimeId ?? ''}`}>Quay lại sơ đồ ghế</Link><div className="mt-6 grid gap-8 lg:grid-cols-[1fr,22rem]"><section><p className="font-label-sm text-primary">Đặt vé Cinema</p><h1 className="mt-2 font-display-lg text-3xl font-bold">Xác nhận thanh toán</h1><p className="mt-3 text-on-surface-variant">Mã đơn {booking.bookingCode}</p><article className="mt-7 overflow-hidden rounded-2xl border border-surface-container-high bg-surface-container-low"><div className="flex gap-5 p-5">{booking.posterUrl ? <img src={booking.posterUrl} alt={`Poster ${booking.movieTitle}`} className="h-36 w-24 flex-none rounded-lg object-cover" /> : <div className="grid h-36 w-24 flex-none place-items-center rounded-lg bg-surface-container text-sm text-on-surface-variant">Poster</div>}<div><h2 className="font-headline-md text-xl font-bold">{booking.movieTitle}</h2><p className="mt-2 text-sm text-on-surface-variant">{date.format(new Date(booking.startsAt))}</p><p className="mt-1 text-sm text-on-surface-variant">Phòng {booking.roomName}</p><p className="mt-3 font-semibold">Ghế {booking.seats.map((seat) => seat.label).join(', ')}</p></div></div></article><div className="mt-6 rounded-2xl border border-surface-container-high bg-surface-container-low p-5"><h2 className="font-headline-md text-lg font-bold">Phương thức thanh toán</h2><div className="mt-4 flex items-center justify-between rounded-xl border border-primary-container bg-primary-container/10 p-4"><span className="font-semibold">VNPAY</span><span className="rounded-full bg-secondary-container/30 px-3 py-1 text-xs font-bold text-secondary">Sandbox / Test Mode</span></div></div></section><aside className="h-fit rounded-2xl border border-surface-container-high bg-surface-container-low p-6"><h2 className="font-headline-md text-xl font-bold">Tóm tắt đơn</h2><div className="mt-5 space-y-3 border-b border-surface-container-high pb-5 text-sm">{booking.seats.map((seat) => <div key={seat.id} className="flex justify-between gap-3"><span>Ghế {seat.label} · {seat.seatType}</span><span>{money.format(seat.unitPrice)}</span></div>)}<div className="flex justify-between"><span>Giảm giá</span><span>{money.format(booking.discountAmount)}</span></div></div><div className="mt-5 flex justify-between text-lg font-bold"><span>Tổng thanh toán</span><span>{money.format(booking.totalAmount)}</span></div><p role="status" className="mt-5 text-sm text-on-surface-variant">{payable ? `Giữ ghế còn ${Math.floor(remaining / 60)}:${String(remaining % 60).padStart(2, '0')}` : 'Thời gian giữ ghế đã kết thúc hoặc đơn không còn thanh toán được.'}</p>{error ? <p role="alert" className="mt-4 rounded-lg bg-error-container/20 p-3 text-sm text-error">{error}</p> : null}<button type="button" onClick={pay} disabled={!payable || paying} className="mt-5 min-h-11 w-full rounded-xl bg-primary-container px-5 py-3 font-bold text-on-primary disabled:opacity-50">{paying ? 'Đang chuyển đến VNPAY…' : 'Thanh toán qua VNPAY'}</button><p className="mt-3 text-xs text-on-surface-variant">Vé chỉ được phát hành sau khi máy chủ xác minh kết quả từ VNPAY.</p></aside></div></main>
}
