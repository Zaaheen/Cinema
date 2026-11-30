import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { toast } from 'react-toastify'
import { getAdminMovies } from '../api/adminMovies'
import { createAdminShowtime, getAdminRooms, getAdminShowtimes } from '../api/adminShowtimes'
import { cinemaDate, cinemaTime, isValidSlot, showtimeError, startsAtWithOffset } from '../lib/showtimeSchedule'
import { getErrorMessage } from '../lib/errors'

const START_HOUR = 8
const END_HOUR = 23
const MINUTES_PER_DAY = (END_HOUR - START_HOUR) * 60
const DRAG_SCROLL_EDGE = 48
const DRAG_SCROLL_STEP = 18
const WEEKDAYS = ['Thứ 2', 'Thứ 3', 'Thứ 4', 'Thứ 5', 'Thứ 6', 'Thứ 7', 'Chủ nhật']
const dayLabel = new Intl.DateTimeFormat('vi-VN', { day: '2-digit', month: '2-digit', timeZone: 'UTC' })

function addDays(date, count) {
  return new Date(Date.parse(`${date}T00:00:00Z`) + count * 86_400_000).toISOString().slice(0, 10)
}

function weekStart(date) {
  const weekday = new Date(`${date}T00:00:00Z`).getUTCDay()
  return addDays(date, -((weekday + 6) % 7))
}

function displayDay(date) {
  return dayLabel.format(new Date(`${date}T00:00:00Z`))
}

function minutesOf(timestamp) {
  const [hour, minute] = cinemaTime(timestamp).split(':').map(Number)
  return hour * 60 + minute
}

function positionInDay(startMinutes, durationMinutes) {
  const start = Math.max(0, startMinutes - START_HOUR * 60)
  const duration = Math.max(0, Math.min(durationMinutes, MINUTES_PER_DAY - start))
  return { top: `${start / MINUTES_PER_DAY * 100}%`, height: `${duration / MINUTES_PER_DAY * 100}%` }
}

function overlaps(items, roomId, date, time, duration) {
  const start = Date.parse(startsAtWithOffset(date, time))
  const end = start + duration * 60_000
  return items.some((item) => item.roomId === Number(roomId) && ['SCHEDULED', 'ONGOING'].includes(item.status)
    && start < new Date(item.endsAt).getTime() + 15 * 60_000 && end + 15 * 60_000 > new Date(item.startsAt).getTime())
}

async function getSchedulableMovies(signal) {
  const statuses = ['NOW_SHOWING', 'COMING_SOON']
  const groups = await Promise.all(statuses.map(async (status) => {
    const first = await getAdminMovies({ status, page: 0, size: 50 }, { signal })
    if (first.totalPages <= 1) return first.content || []
    const rest = await Promise.all(Array.from({ length: first.totalPages - 1 }, (_, index) =>
      getAdminMovies({ status, page: index + 1, size: 50 }, { signal })))
    return [first, ...rest].flatMap((page) => page.content || [])
  }))
  return groups.flat().sort((a, b) => a.title.localeCompare(b.title, 'vi'))
}

export function AdminShowtimeCalendarPage() {
  const [week, setWeek] = useState(() => weekStart(cinemaDate()))
  const [roomId, setRoomId] = useState('')
  const [refresh, setRefresh] = useState(0)
  const [state, setState] = useState({ loading: true, error: '', rooms: [], movies: [], showtimes: [] })
  const [draft, setDraft] = useState(null)
  const [preview, setPreview] = useState(null)
  const [draggedMovieId, setDraggedMovieId] = useState(null)
  const [saving, setSaving] = useState(false)
  const [actionError, setActionError] = useState('')
  const dialogRef = useRef(null)
  const calendarScrollRef = useRef(null)
  const previousFocusRef = useRef(null)
  const days = Array.from({ length: 7 }, (_, index) => addDays(week, index))
  const selectedRoom = state.rooms.find((room) => String(room.id) === roomId)
  const activeRooms = state.rooms.filter((room) => room.status === 'ACTIVE')
  const draftMovie = state.movies.find((movie) => String(movie.id) === String(draft?.movieId))
  const draftRoom = activeRooms.find((room) => String(room.id) === draft?.roomId)
  const draftValid = Boolean(draft && draftMovie && draftRoom && isValidSlot(draft.date, draft.time, draftMovie.durationMinutes))
  const draftConflict = draftValid && overlaps(state.showtimes, draft.roomId, draft.date, draft.time, draftMovie.durationMinutes)

  useEffect(() => {
    if (draft && dialogRef.current && !dialogRef.current.open) {
      dialogRef.current.showModal()
      document.getElementById('studio-schedule-movie')?.focus()
    } else if (!draft && dialogRef.current?.open) {
      dialogRef.current.close()
    }
  }, [draft])

  useEffect(() => {
    const controller = new AbortController()
    let active = true
    queueMicrotask(() => { if (active) setState((current) => ({ ...current, loading: true, error: '' })) })
    const weekDates = Array.from({ length: 7 }, (_, index) => addDays(week, index))
    Promise.all([
      getAdminRooms({ signal: controller.signal }),
      getSchedulableMovies(controller.signal),
      Promise.all(weekDates.map((date) => getAdminShowtimes(date, { signal: controller.signal }))),
    ]).then(([rooms, movies, daily]) => {
      if (active) setState({ loading: false, error: '', rooms, movies, showtimes: daily.flat() })
    }).catch((error) => {
      if (active && error?.code !== 'ERR_CANCELED') setState((current) => ({ ...current, loading: false, error: getErrorMessage(error) }))
    })
    return () => { active = false; controller.abort() }
  }, [week, refresh])

  useEffect(() => {
    if (activeRooms.length && !activeRooms.some((room) => String(room.id) === roomId)) queueMicrotask(() => setRoomId(String(activeRooms[0].id)))
  }, [roomId, activeRooms])

  function slotTime(event) {
    const bounds = event.currentTarget.getBoundingClientRect()
    const minutes = Math.max(START_HOUR * 60, Math.min(END_HOUR * 60 - 15,
      START_HOUR * 60 + Math.floor(((event.clientY - bounds.top) / bounds.height) * MINUTES_PER_DAY / 15) * 15))
    return `${String(Math.floor(minutes / 60)).padStart(2, '0')}:${String(minutes % 60).padStart(2, '0')}`
  }

  function openDraft(date, time, movieId = state.movies[0]?.id) {
    previousFocusRef.current = document.activeElement
    setDraft({ date, time, movieId: String(movieId || ''), roomId: roomId || String(activeRooms[0]?.id || '') })
    setActionError('')
  }

  function closeDraft() {
    dialogRef.current?.close()
    setDraft(null)
    setActionError('')
    previousFocusRef.current?.focus?.()
  }

  function handleDragOver(event, date) {
    if (!draggedMovieId) return
    event.preventDefault()
    event.dataTransfer.dropEffect = 'copy'
    const movie = state.movies.find((item) => String(item.id) === draggedMovieId)
    const time = slotTime(event)
    setPreview((current) => current?.date === date && current.time === time && current.movieId === movie?.id
      ? current : { date, time, movieId: movie?.id || null })
  }

  function scrollWhileDragging(event) {
    if (!draggedMovieId) return
    const scroll = calendarScrollRef.current
    if (!scroll) return
    const bounds = scroll.getBoundingClientRect()
    if (event.clientX < bounds.left + DRAG_SCROLL_EDGE) scroll.scrollLeft -= DRAG_SCROLL_STEP
    else if (event.clientX > bounds.right - DRAG_SCROLL_EDGE) scroll.scrollLeft += DRAG_SCROLL_STEP
    if (event.clientY < bounds.top + DRAG_SCROLL_EDGE) scroll.scrollTop -= DRAG_SCROLL_STEP
    else if (event.clientY > bounds.bottom - DRAG_SCROLL_EDGE) scroll.scrollTop += DRAG_SCROLL_STEP
  }

  function handleDrop(event, date) {
    const movieId = event.dataTransfer.getData('application/x-cinema-movie')
      || event.dataTransfer.getData('text/plain') || draggedMovieId
    if (!state.movies.some((movie) => String(movie.id) === movieId)) return
    event.preventDefault()
    const time = slotTime(event)
    setPreview(null)
    setDraggedMovieId(null)
    openDraft(date, time, movieId)
  }

  async function save(event) {
    event.preventDefault()
    if (!draftValid || draftConflict || saving) return
    setSaving(true)
    setActionError('')
    try {
      await createAdminShowtime({ movieId: Number(draft.movieId), roomId: Number(draft.roomId), startsAt: startsAtWithOffset(draft.date, draft.time) })
      toast.success('Đã tạo suất chiếu.')
      setRoomId(draft.roomId)
      closeDraft()
      setRefresh((value) => value + 1)
    } catch (error) {
      setActionError(showtimeError(error))
    } finally {
      setSaving(false)
    }
  }

  return <section className="studio-calendar" aria-labelledby="studio-calendar-title">
    <header className="studio-heading"><div><p className="eyebrow">ĐIỀU HÀNH RẠP</p><h2 id="studio-calendar-title">Lịch chiếu theo tuần</h2><p>Kéo phim từ khay bên trái vào ngày giờ muốn chiếu, rồi xác nhận trong bảng tạo suất.</p></div><button className="studio-button studio-button--primary" type="button" disabled={state.loading || Boolean(state.error) || !activeRooms.length || !state.movies.length} onClick={() => openDraft(cinemaDate(), '18:00')}>Tạo suất chiếu</button></header>
    {state.loading ? <p className="studio-panel" role="status">Đang tải lịch chiếu…</p> : null}
    {state.error ? <div className="studio-panel" role="alert"><p>Không tải được lịch chiếu: {state.error}</p><button className="studio-button" type="button" onClick={() => setRefresh((value) => value + 1)}>Thử lại</button></div> : null}
    {!state.loading && !state.error ? <>
      <div className="studio-calendar__toolbar"><div><button className="studio-button" type="button" onClick={() => setWeek(addDays(week, -7))}>Tuần trước</button><button className="studio-button" type="button" onClick={() => setWeek(weekStart(cinemaDate()))}>Tuần này</button><button className="studio-button" type="button" onClick={() => setWeek(addDays(week, 7))}>Tuần sau</button></div><strong>{displayDay(week)} – {displayDay(days[6])}</strong><label>Phòng chiếu <select value={roomId} onChange={(event) => { setRoomId(event.target.value); setDraft(null) }}>{activeRooms.map((room) => <option key={room.id} value={room.id}>{room.name}</option>)}</select></label></div>
      {!activeRooms.length ? <p className="studio-panel">Chưa có phòng ACTIVE. Không thể tạo suất chiếu.</p> : <div className="studio-calendar__workspace">
        <aside className="studio-panel studio-calendar__films" aria-label="Phim có thể kéo vào lịch">
          <div className="studio-panel__heading"><h3>Phim xếp lịch</h3><Link to="/admin/movies">Quản lý</Link></div>
          {state.movies.length ? <div className="studio-palette">{state.movies.map((movie) => {
            const movieId = String(movie.id)
            return <button className="studio-palette__movie" key={movie.id} type="button" draggable onDragStart={(event) => {
              setDraggedMovieId(movieId)
              event.dataTransfer.setData('application/x-cinema-movie', movieId)
              event.dataTransfer.setData('text/plain', movieId)
              event.dataTransfer.effectAllowed = 'copy'
            }} onDragEnd={() => { setDraggedMovieId(null); setPreview(null) }} onClick={() => openDraft(cinemaDate(), '18:00', movie.id)} title="Kéo vào lịch hoặc bấm để nhập giờ thủ công">
              <span className="studio-palette__grip" aria-hidden="true" />
              <span className="studio-palette__copy"><strong>{movie.title}</strong><small>{movie.durationMinutes} phút</small></span>
            </button>
          })}</div> : <p>Chưa có phim đang/sắp chiếu để xếp lịch.</p>}
        </aside>
        <div className="studio-calendar__board">
        <div ref={calendarScrollRef} className={`studio-calendar__scroll${draggedMovieId ? ' studio-calendar__scroll--dragging' : ''}`} role="region" aria-label={`Lịch chiếu ${selectedRoom?.name || ''}`} tabIndex="0" onDragOver={scrollWhileDragging}><div className="studio-calendar__grid"><div className="studio-calendar__head"><span>Giờ</span>{days.map((date, index) => <span key={date}>{WEEKDAYS[index]}<small>{displayDay(date)}</small></span>)}</div><div className="studio-calendar__body"><div className="studio-calendar__hours">{Array.from({ length: END_HOUR - START_HOUR }, (_, index) => <span key={index}>{String(index + START_HOUR).padStart(2, '0')}:00</span>)}</div>{days.map((date) => {
          const entries = state.showtimes.filter((item) => String(item.roomId) === roomId && item.status !== 'CANCELLED' && cinemaDate(new Date(item.startsAt)) === date)
          return <div className={`studio-calendar__day${preview?.date === date ? ' studio-calendar__day--target' : ''}`} key={date} onDragOver={(event) => handleDragOver(event, date)} onDragLeave={(event) => { if (!event.currentTarget.contains(event.relatedTarget)) setPreview((current) => current?.date === date ? null : current) }} onDrop={(event) => handleDrop(event, date)} aria-label={`Ngày ${displayDay(date)}`}>
            {entries.map((item) => {
              return <Link className="studio-calendar__event" key={item.id} style={positionInDay(minutesOf(item.startsAt), item.durationMinutes)} to={`/admin/movies/${item.movieId}/edit`} title={`${item.movieTitle} · ${cinemaTime(item.startsAt)}–{cinemaTime(item.endsAt)} · ${item.roomName}`}><strong>{item.movieTitle}</strong><span>{cinemaTime(item.startsAt)}–{cinemaTime(item.endsAt)}</span><small>{item.durationMinutes} phút</small></Link>
            })}
            {preview?.date === date && preview.movieId ? (() => { const movie = state.movies.find((item) => item.id === preview.movieId); const start = Number(preview.time.slice(0, 2)) * 60 + Number(preview.time.slice(3)); const conflict = movie && overlaps(state.showtimes, roomId, date, preview.time, movie.durationMinutes); return movie ? <div className={`studio-calendar__preview${conflict ? ' studio-calendar__preview--conflict' : ''}`} style={positionInDay(start, movie.durationMinutes)}><strong>{movie.title}</strong><span>{preview.time} · {movie.durationMinutes} phút{conflict ? ' · Trùng lịch' : ''}</span></div> : null })() : null}
          </div>
        })}</div></div></div>
        </div>
      </div>}
      <dialog ref={dialogRef} className="studio-calendar__dialog" aria-labelledby="studio-schedule-title" onCancel={(event) => { event.preventDefault(); closeDraft() }}>
        {draft ? <form className="studio-calendar__form" onSubmit={save}>
          <h3 id="studio-schedule-title">Tạo suất chiếu</h3>
          <div className="studio-calendar__fields">
            <label htmlFor="studio-schedule-movie">Phim
              <select id="studio-schedule-movie" required value={draft.movieId} onChange={(event) => setDraft({ ...draft, movieId: event.target.value })}>
                {state.movies.map((movie) => <option value={movie.id} key={movie.id}>{movie.title} · {movie.durationMinutes} phút</option>)}
              </select>
            </label>
            <label htmlFor="studio-schedule-room">Phòng chiếu
              <select id="studio-schedule-room" required value={draft.roomId} onChange={(event) => setDraft({ ...draft, roomId: event.target.value })}>
                {activeRooms.map((room) => <option value={room.id} key={room.id}>{room.name}</option>)}
              </select>
            </label>
            <div className="studio-calendar__date-time">
              <label htmlFor="studio-schedule-date">Ngày chiếu
                <input id="studio-schedule-date" type="date" required value={draft.date} onChange={(event) => setDraft({ ...draft, date: event.target.value })} />
              </label>
              <label htmlFor="studio-schedule-time">Giờ chiếu
                <input id="studio-schedule-time" type="time" step="900" min="08:00" max="22:45" required value={draft.time} onChange={(event) => setDraft({ ...draft, time: event.target.value })} />
              </label>
            </div>
            <label htmlFor="studio-schedule-repeat">Lặp suất mỗi ngày
              <select id="studio-schedule-repeat" value="single" disabled aria-describedby="studio-schedule-repeat-note"><option value="single">Một ngày</option></select>
            </label>
          </div>
          <p id="studio-schedule-repeat-note" className="studio-calendar__note">Mỗi lần lưu tạo một suất chiếu.</p>
          {!draftValid ? <p className="studio-calendar__error" role="alert">Chọn giờ tương lai theo nấc 15 phút, từ 08:00 và kết thúc trước 23:00.</p> : null}
          {draftConflict ? <p className="studio-calendar__error" role="alert">Phòng đã có suất trùng hoặc chưa đủ 15 phút chuẩn bị.</p> : null}
          {actionError ? <p className="studio-calendar__error" role="alert">{actionError}</p> : null}
          <footer className="studio-calendar__actions">
            <button className="studio-button" type="button" onClick={closeDraft}>Hủy</button>
            <button className="studio-button studio-button--primary" type="submit" disabled={!draftValid || draftConflict || saving}>{saving ? 'Đang lưu…' : 'Lưu suất chiếu'}</button>
          </footer>
        </form> : null}
      </dialog>
    </> : null}
  </section>
}
