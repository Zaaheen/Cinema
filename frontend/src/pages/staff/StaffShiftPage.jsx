import { useEffect, useMemo, useState } from 'react'
import { ArrowLeftEndOnRectangleIcon, ArrowRightStartOnRectangleIcon, ClockIcon } from '@heroicons/react/24/outline'
import { toast } from 'react-toastify'
import { checkInShift, checkOutShift, getMyShifts } from '../../api/staffShifts'
import { getErrorMessage } from '../../lib/errors'
import { cinemaDate, cinemaTime } from '../../lib/showtimeSchedule'
import {
  ATTENDANCE_STATUS_LABELS,
  addDays,
  durationMinutes,
  formatMinutes,
  validateDateRange,
} from '../../lib/shiftSchedule'
import '../../styles/staff-shifts.css'
import '../../styles/staff-attendance.css'

const fullDate = new Intl.DateTimeFormat('vi-VN', {
  weekday: 'long', day: '2-digit', month: '2-digit', year: 'numeric', timeZone: 'UTC',
})
const weekdayLabel = new Intl.DateTimeFormat('vi-VN', { weekday: 'long', timeZone: 'UTC' })
const dayMonthLabel = new Intl.DateTimeFormat('vi-VN', { day: '2-digit', month: '2-digit', timeZone: 'UTC' })

function formatWorkDate(date) {
  return fullDate.format(new Date(`${date}T00:00:00Z`))
}

function statusOf(assignment) {
  const key = String(assignment.attendanceStatus || '').toLowerCase()
  return {
    key,
    label: ATTENDANCE_STATUS_LABELS[assignment.attendanceStatus] || assignment.attendanceStatus || '—',
  }
}

export default function StaffShiftPage() {
  const defaultRange = useMemo(() => {
    const today = cinemaDate()
    return { from: addDays(today, -7), to: addDays(today, 21) }
  }, [])
  const [from, setFrom] = useState(defaultRange.from)
  const [to, setTo] = useState(defaultRange.to)
  const [refresh, setRefresh] = useState(0)
  const [state, setState] = useState({ loading: true, error: '', data: null })
  const [todayState, setTodayState] = useState({ loading: true, error: '', data: null })
  const [busyId, setBusyId] = useState(null)
  const [actionError, setActionError] = useState('')
  const [actionErrorId, setActionErrorId] = useState(null)
  const rangeError = validateDateRange(from, to, 32)
  const clientToday = cinemaDate()

  useEffect(() => {
    const controller = new AbortController()
    let active = true
    queueMicrotask(() => { if (active) setTodayState((current) => ({ ...current, loading: true, error: '' })) })
    getMyShifts({ from: clientToday, to: clientToday }, { signal: controller.signal }).then((data) => {
      if (active) setTodayState({ loading: false, error: '', data })
    }).catch((error) => {
      if (active && error?.code !== 'ERR_CANCELED') {
        setTodayState({ loading: false, error: getErrorMessage(error), data: null })
      }
    })
    return () => { active = false; controller.abort() }
  }, [clientToday, refresh])

  useEffect(() => {
    if (rangeError) return undefined
    const controller = new AbortController()
    let active = true
    queueMicrotask(() => { if (active) setState((current) => ({ ...current, loading: true, error: '' })) })
    getMyShifts({ from, to }, { signal: controller.signal }).then((data) => {
      if (active) setState({ loading: false, error: '', data })
    }).catch((error) => {
      if (active && error?.code !== 'ERR_CANCELED') {
        setState({ loading: false, error: getErrorMessage(error), data: null })
      }
    })
    return () => { active = false; controller.abort() }
  }, [from, to, refresh, rangeError])

  const data = state.data
  const serverToday = todayState.data?.today || clientToday
  const assignments = useMemo(() => (Array.isArray(data?.assignments) ? data.assignments : []), [data])
  const todayAssignments = (todayState.data?.assignments || []).filter((assignment) => assignment.workDate === serverToday)
  const otherAssignments = useMemo(
    () => assignments.filter((assignment) => assignment.workDate !== serverToday),
    [assignments, serverToday],
  )

  function resetRange() {
    setFrom(defaultRange.from)
    setTo(defaultRange.to)
    setActionError('')
  }

  async function handleAction(assignment, action) {
    if (busyId != null) return
    setBusyId(assignment.id)
    setActionError('')
    setActionErrorId(assignment.id)
    try {
      const updated = action === 'check-in'
        ? await checkInShift(assignment.id)
        : await checkOutShift(assignment.id)
      const time = action === 'check-in' ? updated?.checkInAt : updated?.checkOutAt
      toast.success(action === 'check-in'
        ? `Đã check-in${time ? ` lúc ${cinemaTime(time)}` : ''}.`
        : `Đã check-out${time ? ` lúc ${cinemaTime(time)}` : ''}.`)
      setRefresh((value) => value + 1)
    } catch (error) {
      setActionError(getErrorMessage(error))
    } finally {
      setBusyId(null)
    }
  }

  return <main className="staff-christmas staff-shifts">
    <div className="staff-shifts__container">
      <header>
        <p className="staff-shifts__context"><ClockIcon aria-hidden="true" /> Ca làm nhân viên</p>
        <h1 className="staff-shifts__title">Lịch ca &amp; chấm công</h1>
        <p className="staff-shifts__subtitle">Xem các ca được phân công, giờ làm cụ thể và tự check-in / check-out khi đi làm. Chỉ tài khoản của bạn có thể chấm công ca của chính mình.</p>
      </header>

      <section className="staff-shifts__panel" aria-labelledby="staff-shifts-today-title">
        <div className="staff-shifts__panel-head">
          <div>
            <h2 id="staff-shifts-today-title">Ca hôm nay</h2>
            <p className="staff-shifts__muted">{formatWorkDate(serverToday)}</p>
          </div>
        </div>

        {actionError && todayAssignments.some((item) => item.id === actionErrorId) ? <p className="staff-shifts__error" role="alert">{actionError}</p> : null}

        {todayState.error ? <div className="staff-shifts__error" role="alert">
          <p>Không tải được ca hôm nay: {todayState.error}</p>
          <button type="button" className="staff-shifts__reset" onClick={() => setRefresh((value) => value + 1)}>Thử lại</button>
        </div> : null}
        {todayState.loading ? <p className="staff-shifts__muted" role="status">Đang tải ca hôm nay…</p> : null}
        {!todayState.loading && !todayState.error && todayAssignments.length === 0 ? <p className="staff-shifts__empty">Hôm nay bạn không có ca làm việc.</p> : <div className="staff-shifts__today-grid">
          {todayAssignments.map((assignment) => {
            const status = statusOf(assignment)
            const busy = busyId === assignment.id
            const scheduledMinutes = durationMinutes(assignment.startTime, assignment.endTime)
            return <article key={assignment.id} className={`staff-shifts__today-card staff-shifts__today-card--${status.key}`}>
              <div className="staff-shifts__today-head">
                <div>
                  <p className="staff-shifts__eyebrow">{assignment.shiftName}</p>
                  <h3>{assignment.startTime}–{assignment.endTime}</h3>
                  <p className="staff-shifts__muted">{formatMinutes(scheduledMinutes)} theo lịch{assignment.note ? ` · ${assignment.note}` : ''}</p>
                </div>
                <span className={`staff-shifts__status staff-shifts__status--${status.key}`}>{status.label}</span>
              </div>

              <dl className="staff-shifts__facts">
                <div><dt>Check-in</dt><dd>{assignment.checkInAt ? cinemaTime(assignment.checkInAt) : 'Chưa'}</dd></div>
                <div><dt>Check-out</dt><dd>{assignment.checkOutAt ? cinemaTime(assignment.checkOutAt) : 'Chưa'}</dd></div>
                <div><dt>Đã làm</dt><dd>{assignment.workedMinutes != null ? formatMinutes(assignment.workedMinutes) : '—'}</dd></div>
                {assignment.lateMinutes > 0 ? <div><dt>Đi muộn</dt><dd>{assignment.lateMinutes} phút</dd></div> : null}
                {assignment.earlyLeaveMinutes > 0 ? <div><dt>Về sớm</dt><dd>{assignment.earlyLeaveMinutes} phút</dd></div> : null}
              </dl>

              {assignment.attendanceStatus === 'NOT_CHECKED_IN' ? <div className="staff-shifts__today-actions">
                <button type="button" className="staff-christmas__button staff-shifts__action" disabled={busyId != null} onClick={() => handleAction(assignment, 'check-in')}>
                  <ArrowRightStartOnRectangleIcon aria-hidden="true" /> {busy ? 'Đang check-in…' : 'Check-in vào ca'}
                </button>
                <p className="staff-shifts__hint">Bạn có thể check-in vào đúng ngày làm việc.</p>
              </div> : null}
              {assignment.attendanceStatus === 'WORKING' ? <div className="staff-shifts__today-actions">
                <button type="button" className="staff-christmas__button staff-shifts__action" disabled={busyId != null} onClick={() => handleAction(assignment, 'check-out')}>
                  <ArrowLeftEndOnRectangleIcon aria-hidden="true" /> {busy ? 'Đang check-out…' : 'Check-out kết ca'}
                </button>
                <p className="staff-shifts__hint">Bấm check-out khi bạn kết thúc ca làm.</p>
              </div> : null}
              {assignment.attendanceStatus === 'COMPLETED' ? <p className="staff-shifts__done" role="status">Ca đã hoàn tất chấm công</p> : null}
              {assignment.attendanceStatus === 'ABSENT' ? <p className="staff-shifts__absent" role="status">Ca này đã kết thúc mà chưa có check-in.</p> : null}
            </article>
          })}
        </div>}
      </section>

      <section className="staff-shifts__panel" aria-labelledby="staff-shifts-schedule-title">
        <div className="staff-shifts__panel-head">
          <div>
            <h2 id="staff-shifts-schedule-title">Lịch ca của tôi</h2>
            <p className="staff-shifts__muted">Mặc định xem từ 7 ngày trước đến 21 ngày tới. Khoảng lọc tối đa 32 ngày.</p>
          </div>
          <div className="staff-shifts__range">
            <label htmlFor="staff-shifts-from">Từ ngày
              <input id="staff-shifts-from" type="date" value={from} onChange={(event) => setFrom(event.target.value)} />
            </label>
            <label htmlFor="staff-shifts-to">Đến ngày
              <input id="staff-shifts-to" type="date" value={to} onChange={(event) => setTo(event.target.value)} />
            </label>
            <button type="button" className="staff-shifts__reset" onClick={resetRange}>Đặt lại</button>
          </div>
        </div>

        {rangeError ? <p className="staff-shifts__error" role="alert">{rangeError}</p> : null}
        {state.error ? <div className="staff-shifts__error" role="alert">
          <p>Không tải được lịch ca: {state.error}</p>
          <button type="button" className="staff-shifts__reset" onClick={() => setRefresh((value) => value + 1)}>Thử lại</button>
        </div> : null}
        {!rangeError && state.loading ? <p className="staff-shifts__muted" role="status">Đang tải lịch ca…</p> : null}

        {!rangeError && !state.loading && !state.error ? (otherAssignments.length ? <ol className="staff-shifts__list">
          {otherAssignments.map((assignment) => {
            const status = statusOf(assignment)
            return <li key={assignment.id} className="staff-shifts__item">
              <div className="staff-shifts__date">
                <span>{weekdayLabel.format(new Date(`${assignment.workDate}T00:00:00Z`))}</span>
                <strong>{dayMonthLabel.format(new Date(`${assignment.workDate}T00:00:00Z`))}</strong>
              </div>
              <div className="staff-shifts__item-main">
                <strong>{assignment.shiftName} · {assignment.startTime}–{assignment.endTime}</strong>
                <span className="staff-shifts__muted">{formatMinutes(durationMinutes(assignment.startTime, assignment.endTime))}{assignment.note ? ` · ${assignment.note}` : ''}</span>
              </div>
              <div className="staff-shifts__item-actions">
                <span className={`staff-shifts__status staff-shifts__status--${status.key}`}>{status.label}</span>
                {assignment.attendanceStatus === 'WORKING' ? <button type="button" className="staff-shifts__reset"
                  disabled={busyId != null} onClick={() => handleAction(assignment, 'check-out')}>
                  {busyId === assignment.id ? 'Đang check-out…' : 'Check-out'}
                </button> : null}
              </div>
              {actionError && actionErrorId === assignment.id ? <p className="staff-shifts__error staff-shifts__item-error" role="alert">{actionError}</p> : null}
            </li>
          })}
        </ol> : <p className="staff-shifts__empty">Không có ca nào khác trong khoảng thời gian này.</p>) : null}
      </section>
    </div>
  </main>
}
