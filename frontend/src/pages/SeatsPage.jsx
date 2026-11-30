import { useEffect, useMemo, useRef, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { createBooking } from '../api/booking'
import { fetchSeatMap } from '../api/catalog'
import { useAuth } from '../auth/useAuth'
import { CinemaFooter, CinemaHeader } from '../components/CinemaSiteChrome'
import { getErrorMessage } from '../lib/errors'
import { selectableSeat, selectedSeatTotal } from '../lib/seatSelection'

const clock = new Intl.DateTimeFormat('vi-VN', { dateStyle: 'full', timeStyle: 'short', timeZone: 'Asia/Ho_Chi_Minh' })
const money = new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND', maximumFractionDigits: 0 })
const labels = { AVAILABLE: 'Còn trống', UNAVAILABLE: 'Không sử dụng', HELD: 'Đang giữ', OWN_HELD: 'Bạn đang giữ', SOLD: 'Đã bán', NOT_FOR_SALE: 'Không bán vé' }
const seatClass = { AVAILABLE: 'bg-surface-container-high text-on-surface', UNAVAILABLE: 'bg-surface-container-lowest text-outline opacity-50', HELD: 'bg-secondary-container/35 text-secondary', OWN_HELD: 'bg-primary-container/40 text-primary', SOLD: 'bg-error-container/40 text-error', NOT_FOR_SALE: 'bg-surface-container-lowest text-outline opacity-60' }

export default function SeatsPage() {
  const navigate = useNavigate()
  const { isAuthenticated, user } = useAuth()
  const [params] = useSearchParams()
  const rawShowtimeId = params.get('showtimeId')
  const showtimeId = rawShowtimeId && /^\d+$/.test(rawShowtimeId) && Number(rawShowtimeId) > 0 ? String(Number(rawShowtimeId)) : null
  const [request, setRequest] = useState(null)
  const [retry, setRetry] = useState(0)
  const [selected, setSelected] = useState([])
  const [creating, setCreating] = useState(false)
  const creatingRef = useRef(false)
  const [createError, setCreateError] = useState('')

  useEffect(() => {
    if (!showtimeId) return undefined
    const controller = new AbortController()
    fetchSeatMap(showtimeId, { signal: controller.signal })
      .then((seatMap) => { if (!controller.signal.aborted) { setSelected([]); setRequest({ showtimeId, retry, seatMap, error: '' }) } })
      .catch((error) => {
        if (error.name !== 'CanceledError' && error.name !== 'AbortError') setRequest({ showtimeId, retry, seatMap: null, error: getErrorMessage(error) })
      })
    return () => controller.abort()
  }, [showtimeId, retry])

  const current = request?.showtimeId === showtimeId && request?.retry === retry
  const seatMap = current ? request.seatMap : null
  const rows = useMemo(() => !seatMap ? [] : Object.entries(seatMap.seats.reduce((all, seat) => ({ ...all, [seat.rowLabel]: [...(all[seat.rowLabel] ?? []), seat] }), {})), [seatMap])
  const hasUnpricedSeats = seatMap?.salesOpen && seatMap.seats.some((seat) => seat.availability === 'AVAILABLE' && seat.unitPrice == null)
  const isMember = isAuthenticated && user?.role === 'MEMBER'
  const selectedSeats = seatMap?.seats.filter((seat) => selected.includes(seat.id)) ?? []
  const total = selectedSeatTotal(seatMap?.seats ?? [], selected)
  const toggleSeat = (id) => setSelected((currentIds) => currentIds.includes(id) ? currentIds.filter((value) => value !== id) : [...currentIds, id])
  const holdSeats = async () => {
    if (creatingRef.current || selected.length === 0 || !isMember) return
    creatingRef.current = true
    setCreating(true)
    setCreateError('')
    try {
      const booking = await createBooking(Number(showtimeId), selected)
      navigate(`/checkout/${booking.id}`)
    } catch (error) {
      setCreateError(getErrorMessage(error))
      setSelected([])
      setRetry((value) => value + 1)
    } finally { creatingRef.current = false; setCreating(false) }
  }

  return <div className="min-h-screen bg-surface text-on-surface"><CinemaHeader /><main className="pb-20 pt-24 md:pb-0"><section className="mx-auto max-w-7xl px-4 py-6 sm:px-6 lg:px-8">
    <Link to="/movies" className="inline-flex min-h-11 items-center gap-1 text-sm text-primary hover:underline"><span className="material-symbols-outlined text-base">arrow_back</span>Quay lại danh sách phim</Link>
    {!rawShowtimeId ? <Notice title="Chưa chọn suất chiếu">Chọn suất chiếu từ trang chi tiết phim.</Notice> : null}
    {rawShowtimeId && !showtimeId ? <Notice title="Không thể xem sơ đồ ghế" error>Mã suất chiếu không hợp lệ.</Notice> : null}
    {showtimeId && !current ? <Notice title="Đang tải sơ đồ ghế" status /> : null}
    {current && request.error ? <div><Notice title="Không thể tải sơ đồ ghế" error>{request.error}</Notice><button type="button" className="mt-3 min-h-11 rounded-lg bg-primary-container px-5 py-2 font-bold text-on-primary" onClick={() => setRetry((value) => value + 1)}>Thử lại</button></div> : null}
    {seatMap ? <section className="mt-5 overflow-hidden rounded-2xl border border-surface-container-highest bg-surface-container-low shadow-2xl"><header className="flex flex-wrap items-center justify-between gap-4 border-b border-surface-container-highest bg-surface-container px-5 py-4"><div><div className="flex flex-wrap items-center gap-2 text-xs text-on-surface-variant"><span className="rounded bg-secondary-container/25 px-2 py-1 font-bold text-secondary">{seatMap.showtime.roomName}</span><span>•</span><span>{clock.format(new Date(seatMap.showtime.startsAt))}</span></div><h1 className="mt-1 font-headline-md text-2xl font-bold uppercase">Chọn ghế</h1><p className="mt-1 text-sm text-on-surface-variant">{seatMap.showtime.movieTitle}</p></div><div className="rounded-lg bg-surface-container-high px-3 py-2 text-sm font-semibold">{seatMap.salesOpen ? 'Suất chiếu đang mở bán' : 'Suất chiếu hiện không bán vé'}</div></header>
      <div className="p-4 sm:p-6"><div className="mx-auto max-w-4xl rounded-t-[50%] border-t-4 border-primary-container/80 pt-3 text-center text-xs font-bold uppercase tracking-[0.2em] text-on-surface-variant">Màn hình chiếu / Screen</div>
        {!seatMap.salesOpen ? <p className="mt-6 rounded-xl bg-surface-container p-4 text-sm text-on-surface-variant">Suất này không bán vé online. Vui lòng chọn suất chiếu khác.</p> : null}
        {hasUnpricedSeats ? <p className="mt-6 rounded-xl bg-surface-container p-4 text-sm text-on-surface-variant">Một số ghế chưa có giá vé nên hiện chưa thể chọn.</p> : null}
        {rows.length === 0 ? <p className="mt-8 rounded-xl bg-surface-container p-5 text-on-surface-variant">Sơ đồ ghế của phòng này đang được cập nhật.</p> : <><p className="mt-6 text-center text-sm text-on-surface-variant">Chọn ghế còn trống. Kéo ngang để xem hết hàng trên màn hình nhỏ.</p><div className="mx-auto mt-6 max-w-4xl space-y-3 overflow-x-auto pb-3">{rows.map(([label, seats]) => <div key={label} className="flex min-w-max items-center justify-center gap-2" aria-label={`Hàng ${label}`}><span className="w-6 text-center text-sm font-bold text-on-surface-variant">{label}</span><div className="flex flex-nowrap justify-center gap-2">{seats.map((seat) => selectableSeat(seat) && isMember && seatMap.salesOpen ? <button key={seat.id} type="button" aria-label={`Ghế ${label}${seat.seatNumber}, ${money.format(seat.unitPrice)}`} aria-pressed={selected.includes(seat.id)} onClick={() => toggleSeat(seat.id)} className={`grid h-11 w-11 flex-none place-items-center rounded-t-md text-sm font-bold focus-visible:outline focus-visible:outline-2 focus-visible:outline-primary ${selected.includes(seat.id) ? 'bg-primary-container text-on-primary' : seatClass.AVAILABLE}`}>{seat.seatNumber}</button> : <span key={seat.id} title={`${label}${seat.seatNumber}: ${seat.availability === 'AVAILABLE' && seat.unitPrice == null ? 'Chưa có giá vé' : labels[seat.availability]}`} className={`grid h-11 w-11 flex-none place-items-center rounded-t-md text-sm font-bold ${seatClass[seat.availability]}`}>{seat.seatNumber}<span className="sr-only">, {labels[seat.availability]}</span></span>)}</div><span className="w-6 text-center text-sm font-bold text-on-surface-variant">{label}</span></div>)}</div></>}
        <div className="mt-8 grid gap-2 rounded-xl bg-surface-container p-4 text-sm sm:grid-cols-3">{Object.entries(labels).map(([status, label]) => <div key={status} className="flex items-center gap-2"><i className={`h-3 w-3 rounded-sm ${seatClass[status]}`} /><span>{label}</span></div>)}</div>
        {seatMap.salesOpen && !isMember ? <p className="mt-6 rounded-xl border border-surface-container-highest bg-surface-container p-4 text-sm text-on-surface-variant"><Link className="font-bold text-primary underline" to="/login">Đăng nhập tài khoản thành viên</Link> để chọn ghế.</p> : null}
        {seatMap.salesOpen && isMember ? <div className="mt-6 rounded-xl border border-surface-container-highest bg-surface-container p-4">
          <h2 className="font-headline-md text-lg font-bold">Đơn của bạn</h2>
          <p className="mt-1 text-sm text-on-surface-variant">Giá vé do Cinema cung cấp. Tổng cuối cùng được xác nhận khi giữ ghế.</p>
          <div className="mt-4 space-y-2 border-b border-surface-container-highest pb-4 text-sm">{selectedSeats.length ? selectedSeats.map((seat) => <div key={seat.id} className="flex justify-between gap-3"><span>Ghế {seat.rowLabel}{seat.seatNumber} · {seat.seatType}</span><strong>{money.format(seat.unitPrice)}</strong></div>) : <p className="text-on-surface-variant">Chọn ít nhất một ghế để tiếp tục.</p>}</div>
          <div className="mt-4 flex items-center justify-between gap-3"><span>Tạm tính</span><strong className="text-xl">{money.format(total)}</strong></div>
          {createError ? <p role="alert" className="mt-4 rounded-lg bg-error-container/20 p-3 text-sm text-error">{createError} Sơ đồ ghế đã được cập nhật; vui lòng chọn lại.</p> : null}
          <div className="mt-5 flex flex-wrap gap-3"><button type="button" onClick={holdSeats} disabled={!selected.length || creating} className="min-h-11 rounded-lg bg-primary-container px-5 py-2 font-bold text-on-primary disabled:opacity-50 focus-visible:outline focus-visible:outline-2 focus-visible:outline-primary">{creating ? 'Đang giữ ghế…' : 'Giữ ghế và tiếp tục'}</button><button type="button" onClick={() => setRetry((value) => value + 1)} className="min-h-11 rounded-lg border border-surface-container-highest px-5 py-2 font-semibold focus-visible:outline focus-visible:outline-2 focus-visible:outline-primary">Cập nhật sơ đồ ghế</button></div>
        </div> : null}
      </div></section> : null}
  </section></main><CinemaFooter /></div>
}

function Notice({ title, children, error, status }) { return <section className={`mt-5 rounded-xl border p-5 ${error ? 'border-error bg-error-container/20 text-error' : 'border-surface-container-highest bg-surface-container'}`}><h1 className="font-headline-sm text-xl font-bold">{title}</h1><p role={error ? 'alert' : status ? 'status' : undefined} className="mt-2 text-sm">{children}</p></section> }
