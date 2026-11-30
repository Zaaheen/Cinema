import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { TicketQr } from '../components/TicketQr'
import { cancelBooking, fetchBookingTickets, fetchMyBookings } from '../api/booking'
import { getErrorMessage } from '../lib/errors'

const money = new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND', maximumFractionDigits: 0 })
const date = new Intl.DateTimeFormat('vi-VN', { dateStyle: 'medium', timeStyle: 'short', timeZone: 'Asia/Ho_Chi_Minh' })
const statusLabel = { PENDING_PAYMENT: 'Chờ thanh toán', PAID: 'Đã thanh toán', EXPIRED: 'Hết hạn giữ ghế', CANCELLED: 'Đã hủy', REFUND_PENDING: 'Chờ admin hoàn tiền', REFUNDED: 'Đã hoàn tiền', RECONCILIATION_REQUIRED: 'Cần đối soát' }

export default function MyBookingsPage() {
  const [bookings, setBookings] = useState(null)
  const [error, setError] = useState('')
  const [selected, setSelected] = useState(null)
  const [tickets, setTickets] = useState([])
  const [ticketError, setTicketError] = useState('')
  const [loadingTickets, setLoadingTickets] = useState(false)
  const [now, setNow] = useState(0)
  const [cancelling, setCancelling] = useState(null)
  const [pendingCancel, setPendingCancel] = useState(null)
  const cancelDialogRef = useRef(null)

  useEffect(() => { const tick = () => setNow(Date.now()); tick(); const timer = window.setInterval(tick, 1000); return () => window.clearInterval(timer) }, [])

  useEffect(() => {
    const controller = new AbortController()
    fetchMyBookings({ signal: controller.signal }).then(setBookings).catch((failure) => {
      if (failure.name !== 'CanceledError' && failure.name !== 'AbortError') setError(getErrorMessage(failure))
    })
    return () => controller.abort()
  }, [])

  const viewTickets = async (id) => {
    if (selected === id) { setSelected(null); return }
    setSelected(id); setTickets([]); setTicketError(''); setLoadingTickets(true)
    try { setTickets(await fetchBookingTickets(id)) } catch (failure) { setTicketError(getErrorMessage(failure)) } finally { setLoadingTickets(false) }
  }

  const cancel = async (booking) => {
    if (!booking) return
    setCancelling(booking.id); setError('')
    try {
      const result = await cancelBooking(booking.id)
      setBookings((old) => old.map((item) => item.id === booking.id ? { ...item, status: result.bookingStatus } : item))
      setSelected(null)
      cancelDialogRef.current?.close()
    } catch (failure) { setError(getErrorMessage(failure)) } finally { setCancelling(null) }
  }

  return <div className="mx-auto max-w-6xl px-4 py-8 sm:px-6 lg:py-12"><Link to="/member" className="text-primary underline">Quay lại tài khoản</Link><h1 className="mt-5 font-display-lg text-3xl font-bold">Đơn đặt vé của tôi</h1><p className="mt-2 text-on-surface-variant">Trạng thái lấy trực tiếp từ Cinema. Vé chỉ hiện sau khi được phát hành.</p>{error ? <p role="alert" className="mt-6 text-error">{error}</p> : null}{bookings === null && !error ? <p role="status" className="mt-6">Đang tải đơn đặt vé…</p> : null}{bookings?.length === 0 ? <div className="mt-7 rounded-2xl border border-surface-container-high bg-surface-container-low p-6">Bạn chưa có đơn đặt vé. <Link className="text-primary underline" to="/movies">Xem lịch chiếu</Link></div> : null}<div className="mt-7 space-y-4">{bookings?.map((booking) => <article key={booking.id} className="rounded-2xl border border-surface-container-high bg-surface-container-low p-5 sm:p-6"><div className="flex flex-wrap items-start justify-between gap-3"><div><p className="text-sm text-on-surface-variant">{booking.bookingCode} · {date.format(new Date(booking.startsAt))}</p><h2 className="mt-1 font-headline-md text-xl font-bold">{booking.movieTitle}</h2><p className="mt-2 text-sm">Phòng {booking.roomName} · Ghế {booking.seats.map((seat) => seat.label).join(', ')}</p><p className="mt-2 text-xs text-on-surface-variant">Payment: {booking.latestPaymentStatus ?? 'Chưa tạo'}</p>{booking.requiresPaymentReconciliation ? <p className="mt-2 text-sm font-semibold text-error">Có khoản thanh toán cần đối soát thủ công.</p> : null}</div><span className="rounded-full bg-surface-container px-3 py-1.5 text-sm font-semibold">{statusLabel[booking.status] ?? booking.status}</span></div><div className="mt-5 flex flex-wrap items-center justify-between gap-3 border-t border-surface-container-high pt-4"><strong>{money.format(booking.totalAmount)}</strong><div className="flex flex-wrap gap-3">{booking.status === 'PENDING_PAYMENT' && new Date(booking.expiresAt).getTime() > now ? <Link className="text-primary underline" to={`/checkout/${booking.id}`}>Thanh toán</Link> : null}{booking.status === 'PAID' ? <button type="button" className="text-primary underline" aria-expanded={selected === booking.id} onClick={() => viewTickets(booking.id)}>{selected === booking.id ? 'Ẩn vé' : 'Xem vé'}</button> : null}{['PENDING_PAYMENT', 'PAID'].includes(booking.status) && new Date(booking.startsAt).getTime() - now > 2 * 60 * 60 * 1000 ? <button type="button" disabled={cancelling === booking.id} className="text-error underline disabled:opacity-50" onClick={() => { setError(''); setPendingCancel(booking); cancelDialogRef.current?.showModal() }}>{cancelling === booking.id ? 'Đang hủy…' : 'Hủy đơn'}</button> : null}</div></div>{selected === booking.id ? <div className="mt-4 rounded-xl bg-surface-container p-4">{ticketError ? <p role="alert" className="text-error">{ticketError}</p> : loadingTickets ? <p role="status">Đang tải vé…</p> : tickets.length ? <ul className="space-y-3">{tickets.map((ticket) => <li key={ticket.id}><TicketQr ticket={ticket} /></li>)}</ul> : <p>Chưa có vé được phát hành.</p>}</div> : null}</article>)}</div><dialog ref={cancelDialogRef} onCancel={(event) => { if (cancelling !== null) event.preventDefault() }} onClose={() => setPendingCancel(null)} className="booking-cancel-dialog" aria-labelledby="booking-cancel-title"><div><p className="booking-cancel-dialog__eyebrow">Xác nhận hủy</p><h2 id="booking-cancel-title">Hủy đơn {pendingCancel?.bookingCode}?</h2><p>{pendingCancel?.status === 'PAID' ? 'Vé sẽ vô hiệu hóa ngay. Đơn chuyển sang chờ admin hoàn tiền thủ công.' : 'Yêu cầu hủy sẽ được gửi tới Cinema.'}</p>{error ? <p role="alert" className="booking-cancel-dialog__error">{error}</p> : null}<div className="booking-cancel-dialog__actions"><button type="button" onClick={() => cancelDialogRef.current?.close()} disabled={cancelling !== null}>Giữ đơn</button><button type="button" className="booking-cancel-dialog__confirm" onClick={() => cancel(pendingCancel)} disabled={cancelling !== null}>{cancelling !== null ? 'Đang hủy…' : 'Xác nhận hủy'}</button></div></div></dialog></div>
}
