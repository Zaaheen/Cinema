import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { getAdminMovies } from '../api/adminMovies'
import { getAdminShowtimes } from '../api/adminShowtimes'
import { cinemaDate, cinemaTime } from '../lib/showtimeSchedule'
import { getErrorMessage } from '../lib/errors'

const dateLabel = new Intl.DateTimeFormat('vi-VN', { timeZone: 'Asia/Ho_Chi_Minh', dateStyle: 'full' })

export function AdminDashboardPage() {
  const [now, setNow] = useState(() => Date.now())
  const day = cinemaDate(new Date(now))
  const [refresh, setRefresh] = useState(0)
  const [state, setState] = useState({ loading: true, error: '', movies: [], movieCount: 0, showtimes: [] })

  useEffect(() => {
    const timer = window.setInterval(() => setNow(Date.now()), 30_000)
    return () => window.clearInterval(timer)
  }, [])

  useEffect(() => {
    const controller = new AbortController()
    let active = true
    queueMicrotask(() => { if (active) setState((current) => ({ ...current, loading: true, error: '' })) })
    Promise.all([
      getAdminMovies({ status: 'NOW_SHOWING', page: 0, size: 12 }, { signal: controller.signal }),
      getAdminShowtimes(day, { signal: controller.signal }),
    ]).then(([movies, showtimes]) => {
      if (active) setState({ loading: false, error: '', movies: movies.content || [], movieCount: movies.totalElements || 0, showtimes })
    }).catch((error) => {
      if (active && error?.code !== 'ERR_CANCELED') setState((current) => ({ ...current, loading: false, error: getErrorMessage(error) }))
    })
    return () => { active = false; controller.abort() }
  }, [day, refresh])

  const showtimes = state.showtimes.filter((item) => item.status !== 'CANCELLED').sort((a, b) => new Date(a.startsAt) - new Date(b.startsAt))
  const active = showtimes.filter((item) => ['SCHEDULED', 'ONGOING'].includes(item.status) && new Date(item.startsAt).getTime() <= now && now < new Date(item.endsAt).getTime())
  const next = showtimes.find((item) => item.status === 'SCHEDULED' && new Date(item.startsAt).getTime() > now)

  return <section className="studio-dashboard" aria-labelledby="studio-dashboard-title">
    <header className="studio-heading">
      <div><p className="eyebrow">CINEMA STUDIO</p><h2 id="studio-dashboard-title">Tổng quan vận hành</h2><p>{dateLabel.format(new Date(now))} · Dữ liệu từ hệ thống Cinema</p></div>
      <Link className="studio-button studio-button--primary" to="/admin/schedule">Mở lịch chiếu</Link>
    </header>
    {state.loading ? <p className="studio-panel" role="status">Đang tải phim và suất chiếu…</p> : null}
    {state.error ? <div className="studio-panel" role="alert"><p>Không tải được dữ liệu: {state.error}</p><button className="studio-button" type="button" onClick={() => setRefresh((value) => value + 1)}>Thử lại</button></div> : null}
    {!state.loading && !state.error ? <>
      {active.length ? <div className="studio-active-grid">{active.map((item) => {
        const total = Math.max(1, item.durationMinutes)
        const elapsed = Math.min(total, Math.max(0, Math.floor((now - new Date(item.startsAt).getTime()) / 60_000)))
        return <article className="studio-active" key={item.id}>
          <div><span className="studio-active__label">ĐANG CHIẾU</span><h3>{item.movieTitle}</h3><p>{item.roomName} · Bắt đầu {cinemaTime(item.startsAt)}</p></div>
          <div className="studio-active__progress"><strong>{elapsed} / {total}</strong><span>phút đã chiếu / tổng thời lượng</span><progress max={total} value={elapsed} aria-label={`Tiến độ chiếu ${item.movieTitle}`} /></div>
        </article>
      })}</div> : <div className="studio-active"><div><span className="studio-active__label">TRẠNG THÁI HIỆN TẠI</span><h3>Chưa có suất đang chiếu</h3><p>{next ? `Suất tiếp theo: ${next.movieTitle} · ${cinemaTime(next.startsAt)} · ${next.roomName}` : 'Hôm nay chưa còn suất chiếu sắp tới.'}</p></div></div>}
      <div className="studio-metrics">
        <article><span>Phim đang chiếu</span><strong>{state.movieCount}</strong></article>
        <article><span>Suất chiếu hôm nay</span><strong>{showtimes.length}</strong></article>
        <article><span>Đang chiếu lúc này</span><strong>{active.length}</strong></article>
      </div>
      <div className="studio-columns">
        <section className="studio-panel"><div className="studio-panel__heading"><h3>Suất chiếu hôm nay</h3><Link to="/admin/schedule">Xem lịch</Link></div>
          {showtimes.length ? <ul className="studio-show-list">{showtimes.map((item) => <li key={item.id}><time>{cinemaTime(item.startsAt)}</time><div><strong>{item.movieTitle}</strong><span>{item.roomName} · {item.durationMinutes} phút</span></div><span>{new Date(item.startsAt).getTime() <= now && now < new Date(item.endsAt).getTime() ? 'Đang chiếu' : new Date(item.endsAt).getTime() <= now ? 'Đã kết thúc' : 'Sắp chiếu'}</span></li>)}</ul> : <p>Chưa có suất chiếu trong ngày.</p>}
        </section>
        <section className="studio-panel"><div className="studio-panel__heading"><h3>Phim đang chiếu</h3><Link to="/admin/movies">Quản lý phim</Link></div>
          {state.movies.length ? <ul className="studio-movie-list">{state.movies.map((movie) => <li key={movie.id}>{movie.posterUrl ? <img src={movie.posterUrl} alt="" /> : <span className="studio-movie-list__placeholder" aria-hidden="true">C</span>}<div><strong>{movie.title}</strong><span>{movie.genre} · {movie.durationMinutes} phút</span></div></li>)}</ul> : <p>Chưa có phim ở trạng thái đang chiếu.</p>}
        </section>
      </div>
      <p className="studio-footnote">Báo cáo doanh thu, bán vé tại quầy và lịch nhân viên sẽ được kết nối khi API và quyền tương ứng được duyệt.</p>
    </> : null}
  </section>
}
