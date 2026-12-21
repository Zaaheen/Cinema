import { Fragment, useEffect, useMemo, useRef, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { ChevronLeftIcon, ChevronRightIcon, PlusIcon } from '@heroicons/react/24/outline'
import { toast } from 'react-toastify'
import {
  createShiftAssignment,
  deleteShiftAssignment,
  getAdminShiftAttendance,
  getAdminShiftSchedule,
  updateShiftAssignment,
} from '../api/adminShifts'
import { getErrorMessage } from '../lib/errors'
import '../styles/shift-calendar-base.css'
import '../styles/admin-shifts.css'
import { cinemaDate } from '../lib/showtimeSchedule'
import { AttendanceReportDetails } from '../components/AttendanceReportDetails'
import {
  ATTENDANCE_STATUS_LABELS,
  WEEKDAYS,
  addDays,
  formatMinutes,
  isAssignmentLocked,
  shiftFor,
  toMinutes,
  validateDateRange,
  validateShiftDraft,
  weekDays,
  weekStart,
} from '../lib/shiftSchedule'

const DRAG_SCROLL_EDGE = 48
const DRAG_SCROLL_STEP = 18
const DRAG_EMPLOYEE = 'application/x-cinema-shift-employee'
const DRAG_ASSIGNMENT = 'application/x-cinema-shift-assignment'

const dayLabel = new Intl.DateTimeFormat('vi-VN', { day: '2-digit', month: '2-digit', timeZone: 'UTC' })
const fullDateLabel = new Intl.DateTimeFormat('vi-VN', {
  weekday: 'short', day: '2-digit', month: '2-digit', year: 'numeric', timeZone: 'UTC',
})

function displayDay(date) {
  return dayLabel.format(new Date(`${date}T00:00:00Z`))
}

function displayFullDate(date) {
  return fullDateLabel.format(new Date(`${date}T00:00:00Z`))
}

function lockReasonOf(assignment) {
  return assignment?.checkInAt ? 'attendance' : ''
}

export function AdminShiftCalendarPage() {
  const [searchParams] = useSearchParams()
  const today = cinemaDate()
  const initialWeek = weekStart(today)
  const [week, setWeek] = useState(initialWeek)
  const [selectedDay, setSelectedDay] = useState(today)
  const [refresh, setRefresh] = useState(0)
  const [schedule, setSchedule] = useState({
    loading: true, error: '', shifts: [], employees: [], assignments: [],
  })
  const [reportFrom, setReportFrom] = useState(initialWeek)
  const [reportTo, setReportTo] = useState(addDays(initialWeek, 6))
  const [report, setReport] = useState({ loading: true, error: '', data: null })
  const [employeeQuery, setEmployeeQuery] = useState('')
  const [draft, setDraft] = useState(null)
  const [drag, setDrag] = useState(null)
  const [dropTarget, setDropTarget] = useState(null)
  const [busy, setBusy] = useState(false)
  const [actionError, setActionError] = useState('')
  const dialogRef = useRef(null)
  const scrollRef = useRef(null)
  const previousFocusRef = useRef(null)

  const days = useMemo(() => weekDays(week), [week])
  const { shifts, employees, assignments } = schedule
  const filteredEmployees = employees.filter((employee) => {
    const query = employeeQuery.trim().toLowerCase()
    if (!query) return true
    return `${employee.fullName || ''} ${employee.username || ''}`.toLowerCase().includes(query)
  })
  const draftShift = draft ? shiftFor(draft.shiftId, shifts) : null
  const locked = Boolean(draft?.lockedReason)
  const validationError = draft && !locked
    ? validateShiftDraft(draft, { shifts, assignments, today, excludeId: draft.assignmentId ?? null })
    : ''
  const canSave = Boolean(draft) && !locked && !validationError && !busy
  const reportRangeError = validateDateRange(reportFrom, reportTo, 32)

  useEffect(() => {
    const controller = new AbortController()
    let active = true
    queueMicrotask(() => { if (active) setSchedule((current) => ({ ...current, loading: true, error: '' })) })
    getAdminShiftSchedule(week, { signal: controller.signal }).then((data) => {
      if (!active) return
      setSchedule({
        loading: false,
        error: '',
        shifts: Array.isArray(data?.shifts) ? data.shifts : [],
        employees: Array.isArray(data?.employees) ? data.employees : [],
        assignments: Array.isArray(data?.assignments) ? data.assignments : [],
      })
    }).catch((error) => {
      if (active && error?.code !== 'ERR_CANCELED') {
        setSchedule((current) => ({ ...current, loading: false, error: getErrorMessage(error) }))
      }
    })
    return () => { active = false; controller.abort() }
  }, [week, refresh])

  useEffect(() => {
    if (reportRangeError) return undefined
    const controller = new AbortController()
    let active = true
    queueMicrotask(() => { if (active) setReport((current) => ({ ...current, loading: true, error: '' })) })
    getAdminShiftAttendance({ from: reportFrom, to: reportTo }, { signal: controller.signal }).then((data) => {
      if (active) setReport({ loading: false, error: '', data })
    }).catch((error) => {
      if (active && error?.code !== 'ERR_CANCELED') {
        setReport({ loading: false, error: getErrorMessage(error), data: null })
      }
    })
    return () => { active = false; controller.abort() }
  }, [reportFrom, reportTo, reportRangeError, refresh])

  useEffect(() => {
    const dialog = dialogRef.current
    if (!dialog) return
    if (draft && !dialog.open) {
      dialog.showModal()
      const focusable = dialog.querySelector('select:not(:disabled), input:not(:disabled), button:not(:disabled)')
      focusable?.focus()
    } else if (!draft && dialog.open) {
      dialog.close()
    }
  }, [draft])

  function changeWeek(nextWeek) {
    setWeek(nextWeek)
    setSelectedDay(nextWeek === initialWeek ? today : nextWeek)
    setReportFrom(nextWeek)
    setReportTo(addDays(nextWeek, 6))
  }

  function closeDraft() {
    dialogRef.current?.close()
    setDraft(null)
    setActionError('')
    previousFocusRef.current?.focus?.()
  }

  function openCreate({ employeeId, shiftId, workDate } = {}) {
    const shift = shiftFor(shiftId, shifts) || shifts[0]
    if (!shift || !employees.length) return
    const requestedEmployee = employeeId || searchParams.get('employeeId')
    const chosenEmployee = employees.find((employee) => String(employee.id) === String(requestedEmployee))
    previousFocusRef.current = document.activeElement
    setDraft({
      assignmentId: null,
      employeeId: String(chosenEmployee?.id || employees[0].id),
      shiftId: String(shift.id),
      workDate: workDate || selectedDay,
      startTime: shift.startTime,
      endTime: shift.endTime,
      note: '',
      lockedReason: '',
    })
    setActionError('')
  }

  function openEdit(assignment) {
    previousFocusRef.current = document.activeElement
    setDraft({
      assignmentId: assignment.id,
      employeeId: String(assignment.employeeId),
      shiftId: String(assignment.shiftId),
      workDate: assignment.workDate,
      startTime: assignment.startTime,
      endTime: assignment.endTime,
      note: assignment.note || '',
      lockedReason: lockReasonOf(assignment, today),
    })
    setActionError('')
  }

  function changeDraftShift(nextShiftId) {
    const nextShift = shiftFor(nextShiftId, shifts)
    setDraft((current) => {
      if (!current) return current
      const start = toMinutes(current.startTime)
      const end = toMinutes(current.endTime)
      const nextStart = nextShift ? toMinutes(nextShift.startTime) : null
      const nextEnd = nextShift ? toMinutes(nextShift.endTime) : null
      const stillInside = nextStart != null && nextEnd != null && start != null && end != null
        && start < end && start >= nextStart && end <= nextEnd
      return {
        ...current,
        shiftId: String(nextShiftId),
        ...(stillInside ? {} : { startTime: nextShift?.startTime || '', endTime: nextShift?.endTime || '' }),
      }
    })
  }

  function startEmployeeDrag(event, employeeId) {
    const id = String(employeeId)
    event.dataTransfer.setData(DRAG_EMPLOYEE, id)
    event.dataTransfer.setData('text/plain', id)
    event.dataTransfer.effectAllowed = 'copy'
    setDrag({ type: 'employee', id })
  }

  function startAssignmentDrag(event, assignment) {
    if (isAssignmentLocked(assignment, today)) {
      event.preventDefault()
      return
    }
    const id = String(assignment.id)
    event.dataTransfer.setData(DRAG_ASSIGNMENT, id)
    event.dataTransfer.setData('text/plain', id)
    event.dataTransfer.effectAllowed = 'move'
    setDrag({ type: 'assignment', id })
  }

  function endDrag() {
    setDrag(null)
    setDropTarget(null)
  }

  function scrollWhileDragging(event) {
    if (!drag) return
    const scroll = scrollRef.current
    if (!scroll) return
    const bounds = scroll.getBoundingClientRect()
    if (event.clientX < bounds.left + DRAG_SCROLL_EDGE) scroll.scrollLeft -= DRAG_SCROLL_STEP
    else if (event.clientX > bounds.right - DRAG_SCROLL_EDGE) scroll.scrollLeft += DRAG_SCROLL_STEP
    if (event.clientY < bounds.top + DRAG_SCROLL_EDGE) scroll.scrollTop -= DRAG_SCROLL_STEP
    else if (event.clientY > bounds.bottom - DRAG_SCROLL_EDGE) scroll.scrollTop += DRAG_SCROLL_STEP
  }

  function handleDragOver(event, date, shiftId) {
    if (!drag) return
    event.preventDefault()
    event.dataTransfer.dropEffect = drag.type === 'employee' ? 'copy' : 'move'
    setDropTarget((current) => current?.date === date && String(current.shiftId) === String(shiftId)
      ? current : { date, shiftId: String(shiftId) })
  }

  function handleDragLeave(event, date, shiftId) {
    if (event.currentTarget.contains(event.relatedTarget)) return
    setDropTarget((current) => current?.date === date && String(current.shiftId) === String(shiftId)
      ? null : current)
  }

  function handleDrop(event, date, shiftId) {
    const employeeId = event.dataTransfer.getData(DRAG_EMPLOYEE)
      || (drag?.type === 'employee' ? drag.id : '')
    const assignmentId = event.dataTransfer.getData(DRAG_ASSIGNMENT)
      || (drag?.type === 'assignment' ? drag.id : '')
    event.preventDefault()
    endDrag()
    const targetShift = shiftFor(shiftId, shifts)
    if (!targetShift) return

    if (assignmentId) {
      const assignment = assignments.find((item) => String(item.id) === String(assignmentId))
      if (!assignment) return
      if (isAssignmentLocked(assignment, today)) {
        toast.info('Phân ca đã chấm công hoặc ở ngày đã qua nên không thể chuyển.')
        return
      }
      const sameShift = String(assignment.shiftId) === String(targetShift.id)
      previousFocusRef.current = document.activeElement
      setDraft({
        assignmentId: assignment.id,
        employeeId: String(assignment.employeeId),
        shiftId: String(targetShift.id),
        workDate: date,
        startTime: sameShift ? assignment.startTime : targetShift.startTime,
        endTime: sameShift ? assignment.endTime : targetShift.endTime,
        note: assignment.note || '',
        lockedReason: '',
      })
      setActionError('')
      return
    }

    if (employeeId && employees.some((employee) => String(employee.id) === employeeId)) {
      previousFocusRef.current = document.activeElement
      setDraft({
        assignmentId: null,
        employeeId,
        shiftId: String(targetShift.id),
        workDate: date,
        startTime: targetShift.startTime,
        endTime: targetShift.endTime,
        note: '',
        lockedReason: '',
      })
      setActionError('')
    }
  }

  async function save(event) {
    event.preventDefault()
    if (!canSave) return
    setBusy(true)
    setActionError('')
    const payload = {
      employeeId: Number(draft.employeeId),
      shiftId: Number(draft.shiftId),
      workDate: draft.workDate,
      startTime: draft.startTime,
      endTime: draft.endTime,
      note: draft.note.trim() ? draft.note.trim() : null,
    }
    try {
      if (draft.assignmentId == null) {
        await createShiftAssignment(payload)
        toast.success('Đã thêm phân ca.')
      } else {
        await updateShiftAssignment(draft.assignmentId, payload)
        toast.success('Đã cập nhật phân ca.')
      }
      closeDraft()
      setRefresh((value) => value + 1)
    } catch (error) {
      setActionError(getErrorMessage(error))
    } finally {
      setBusy(false)
    }
  }

  async function remove() {
    if (!draft?.assignmentId || locked || busy) return
    if (!window.confirm('Xóa phân ca này? Hành động không thể hoàn tác.')) return
    setBusy(true)
    setActionError('')
    try {
      await deleteShiftAssignment(draft.assignmentId)
      toast.success('Đã xóa phân ca.')
      closeDraft()
      setRefresh((value) => value + 1)
    } catch (error) {
      setActionError(getErrorMessage(error))
    } finally {
      setBusy(false)
    }
  }

  const summary = report.data?.summary
  const reportRows = report.data?.assignments || []

  return <section className="studio-calendar studio-shifts" aria-labelledby="studio-shifts-title">
    <header className="studio-heading">
      <div>
        <p className="shift-context">Vận hành rạp</p>
        <h2 id="studio-shifts-title">Lịch phân ca theo tuần</h2>
        <p>Phân ca theo ngày, theo dõi giờ làm và trạng thái chấm công của nhân viên.</p>
      </div>
      <div className="shift-heading-actions">
        <Link className="studio-button" to="/admin/staff">Danh sách nhân viên</Link>
        <button className="studio-button studio-button--primary" type="button" disabled={schedule.loading || Boolean(schedule.error) || !employees.length || !shifts.length} onClick={() => openCreate()}><PlusIcon aria-hidden="true" /> Thêm phân ca</button>
      </div>
    </header>

    {schedule.loading ? <p className="studio-panel" role="status">Đang tải lịch phân ca…</p> : null}
    {schedule.error ? <div className="studio-panel" role="alert"><p>Không tải được lịch phân ca: {schedule.error}</p><button className="studio-button" type="button" onClick={() => setRefresh((value) => value + 1)}>Thử lại</button></div> : null}

    {!schedule.loading && !schedule.error ? <>
      <div className="studio-calendar__toolbar shift-toolbar">
        <div className="shift-week-controls">
          <button className="studio-button" type="button" aria-label="Tuần trước" onClick={() => changeWeek(addDays(week, -7))}><ChevronLeftIcon aria-hidden="true" /></button>
          <button className="studio-button" type="button" onClick={() => changeWeek(weekStart(today))}>Tuần này</button>
          <button className="studio-button" type="button" aria-label="Tuần sau" onClick={() => changeWeek(addDays(week, 7))}><ChevronRightIcon aria-hidden="true" /></button>
        </div>
        <strong>{displayFullDate(days[0])} – {displayFullDate(days[6])}</strong>
      </div>

      <p className="shift-instruction">Kéo nhân viên vào ngày và ca để xếp lịch. Bấm vào ô trống hoặc thẻ ca để nhập và lưu giờ làm.</p>
      <div className="shift-day-picker" aria-label="Chọn ngày hiển thị">
        {days.map((date, index) => <button key={date} type="button" aria-pressed={selectedDay === date}
          onClick={() => setSelectedDay(date)}><span>{WEEKDAYS[index]}</span><strong>{displayDay(date)}</strong></button>)}
      </div>
      <div className="studio-calendar__workspace studio-shifts__workspace">
        <aside className="studio-panel studio-calendar__films studio-shifts__employees" aria-label="Nhân viên có thể kéo vào ca">
          <div className="studio-panel__heading">
            <h3>Nhân viên</h3>
            <span className="studio-shifts__count">{filteredEmployees.length}/{employees.length}</span>
          </div>
          <input
            className="studio-shifts__search"
            type="search"
            aria-label="Tìm nhân viên"
            placeholder="Tìm theo tên hoặc tài khoản…"
            value={employeeQuery}
            onChange={(event) => setEmployeeQuery(event.target.value)}
          />
          {employees.length ? (filteredEmployees.length ? <div className="studio-palette studio-shifts__palette">
            {filteredEmployees.map((employee) => <button
              className={`studio-palette__movie${String(employee.id) === searchParams.get('employeeId') ? ' shift-employee--selected' : ''}`}
              key={employee.id}
              type="button"
              draggable
              onDragStart={(event) => startEmployeeDrag(event, employee.id)}
              onDragEnd={endDrag}
              onClick={() => openCreate({ employeeId: employee.id })}
              title="Kéo vào ô ngày + ca hoặc bấm để thêm phân ca"
            >
              <span className="studio-palette__grip" aria-hidden="true" />
              <span className="studio-palette__copy">
                <strong>{employee.fullName || employee.username}</strong>
                <small>@{employee.username}</small>
              </span>
            </button>)}
          </div> : <p className="studio-shifts__muted">Không tìm thấy nhân viên phù hợp.</p>) : <p className="studio-shifts__muted">Chưa có tài khoản nhân viên đang hoạt động (role EMPLOYEE). Không thể xếp ca.</p>}
        </aside>

        <div className="studio-calendar__board studio-shifts__board">
          <div
            ref={scrollRef}
            className={`studio-calendar__scroll studio-shifts__scroll${drag ? ' studio-calendar__scroll--dragging' : ''}`}
            role="region"
            aria-label="Lịch phân ca theo tuần"
            tabIndex="0"
            onDragOver={scrollWhileDragging}
          >
            <div className="studio-shifts__grid">
              <div className="studio-shifts__corner">Ca / Ngày</div>
              {days.map((date, index) => <div data-day-selected={date === selectedDay} className={`studio-shifts__dayhead${date === today ? ' studio-shifts__dayhead--today' : ''}`} key={date}>
                <strong>{WEEKDAYS[index]}</strong>
                <small>{displayDay(date)}{date === today ? ' · Hôm nay' : ''}</small>
              </div>)}
              {shifts.map((shift) => <Fragment key={shift.id}>
                <div className="studio-shifts__shifthead">
                  <strong>{shift.name}</strong>
                  <small>{shift.startTime}–{shift.endTime}</small>
                </div>
                {days.map((date) => {
                  const cellAssignments = assignments
                    .filter((item) => item.workDate === date && String(item.shiftId) === String(shift.id))
                    .sort((first, second) => (toMinutes(first.startTime) ?? 0) - (toMinutes(second.startTime) ?? 0))
                  const isTarget = dropTarget?.date === date && String(dropTarget.shiftId) === String(shift.id)
                  return <div
                    key={`${shift.id}-${date}`}
                    data-day-selected={date === selectedDay}
                    className={`studio-shifts__cell${isTarget ? ' studio-shifts__cell--target' : ''}${cellAssignments.length ? '' : ' studio-shifts__cell--empty'}`}
                    onDragOver={(event) => handleDragOver(event, date, shift.id)}
                    onDragLeave={(event) => handleDragLeave(event, date, shift.id)}
                    onDrop={(event) => handleDrop(event, date, shift.id)}
                    aria-label={`${shift.name} ngày ${displayDay(date)}`}
                  >
                    {cellAssignments.map((assignment) => {
                      const lockedCard = isAssignmentLocked(assignment, today)
                      const status = String(assignment.attendanceStatus || '').toLowerCase()
                      const statusLabel = ATTENDANCE_STATUS_LABELS[assignment.attendanceStatus] || assignment.attendanceStatus
                      return <button
                        className={`studio-shift-card studio-shift-card--${status}`}
                        key={assignment.id}
                        type="button"
                        draggable={!lockedCard}
                        onDragStart={(event) => startAssignmentDrag(event, assignment)}
                        onDragEnd={endDrag}
                        onClick={() => openEdit(assignment)}
                        title={`${assignment.employeeName} · ${assignment.startTime}–${assignment.endTime} · ${statusLabel}${assignment.note ? ` · ${assignment.note}` : ''}`}
                      >
                        <strong>{assignment.employeeName || assignment.employeeUsername}</strong>
                        <span>{assignment.startTime}–{assignment.endTime} · {formatMinutes(toMinutes(assignment.endTime) - toMinutes(assignment.startTime))}</span>
                        <span className="studio-shift-card__meta">
                          <span className={`studio-shifts__badge studio-shifts__badge--${status}`}>{statusLabel}</span>
                          {lockedCard ? <span className="studio-shifts__lock" aria-hidden="true">Khóa</span> : null}
                        </span>
                      </button>
                    })}
                    {isTarget ? <span className="shift-drop-preview">Thả để {drag?.type === 'assignment' ? 'chuyển ca' : 'xếp ca'}</span> : null}
                    {<button className="shift-cell-add" type="button"
                      aria-label={`Thêm phân ca ${shift.name} ngày ${displayFullDate(date)}`}
                      onClick={() => openCreate({ shiftId: shift.id, workDate: date })}>
                      <PlusIcon aria-hidden="true" /> {!cellAssignments.length ? 'Thêm ca' : 'Thêm'}
                    </button>}
                  </div>
                })}
              </Fragment>)}
            </div>
          </div>
        </div>
      </div>
    </> : null}

    <section className="studio-panel studio-shifts__report" aria-labelledby="studio-shifts-report-title">
      <div className="studio-shifts__report-head">
        <div>
          <h3 id="studio-shifts-report-title">Báo cáo chấm công</h3>
          <p>Theo dõi giờ vào, giờ ra và tình trạng từng phân ca.</p>
        </div>
        <div className="studio-shifts__report-filters">
          <label htmlFor="shift-report-from">Từ ngày
            <input id="shift-report-from" type="date" value={reportFrom} onChange={(event) => setReportFrom(event.target.value)} />
          </label>
          <label htmlFor="shift-report-to">Đến ngày
            <input id="shift-report-to" type="date" value={reportTo} onChange={(event) => setReportTo(event.target.value)} />
          </label>
          <button className="studio-button" type="button" onClick={() => { setReportFrom(week); setReportTo(days[6]) }}>Theo tuần đang xem</button>
        </div>
      </div>

      {reportRangeError ? <p className="studio-shifts__error" role="alert">{reportRangeError}</p> : null}
      {!reportRangeError && report.loading ? <p role="status">Đang tải báo cáo chấm công…</p> : null}
      {report.error ? <div className="studio-shifts__error" role="alert">
        <p>Không tải được báo cáo chấm công: {report.error}</p>
        <button className="studio-button" type="button" onClick={() => setRefresh((value) => value + 1)}>Thử lại</button>
      </div> : null}
      {!report.loading && !report.error && !reportRangeError && summary ? <AttendanceReportDetails
        summary={summary} rows={reportRows} from={report.data.fromDate} to={report.data.toDate}
      /> : null}
    </section>

    <dialog
      ref={dialogRef}
      className="studio-calendar__dialog studio-shifts__dialog"
      aria-labelledby="studio-shift-dialog-title"
      onCancel={(event) => { event.preventDefault(); closeDraft() }}
    >
      {draft ? <form className="studio-calendar__form" onSubmit={save}>
        <h3 id="studio-shift-dialog-title">{draft.assignmentId == null ? 'Thêm phân ca' : locked ? 'Chi tiết phân ca' : 'Sửa phân ca'}</h3>
        {locked ? <p className="studio-shifts__notice studio-shifts__notice--locked" role="status">
          {draft.lockedReason === 'attendance'
            ? 'Phân ca đã có dữ liệu chấm công nên không thể sửa hoặc xóa.'
            : 'Phân ca của ngày đã qua nên không thể sửa hoặc xóa.'}
        </p> : null}
        <div className="studio-calendar__fields">
          <label htmlFor="studio-shift-employee">Nhân viên
            <select id="studio-shift-employee" required disabled={locked || draft.assignmentId != null} value={draft.employeeId} onChange={(event) => setDraft({ ...draft, employeeId: event.target.value })}>
              {employees.map((employee) => <option key={employee.id} value={employee.id}>{employee.fullName || employee.username} (@{employee.username})</option>)}
            </select>
          </label>
          <label htmlFor="studio-shift-shift">Ca làm
            <select id="studio-shift-shift" required disabled={locked} value={draft.shiftId} onChange={(event) => changeDraftShift(event.target.value)}>
              {shifts.map((shift) => <option key={shift.id} value={shift.id}>{shift.name} ({shift.startTime}–{shift.endTime})</option>)}
            </select>
          </label>
          <div className="studio-calendar__date-time">
            <label htmlFor="studio-shift-date">Ngày làm
              <input id="studio-shift-date" type="date" required disabled={locked} value={draft.workDate} onChange={(event) => setDraft({ ...draft, workDate: event.target.value })} />
            </label>
            <label htmlFor="studio-shift-start">Giờ bắt đầu
              <input id="studio-shift-start" type="time" required disabled={locked} step="60" value={draft.startTime} onChange={(event) => setDraft({ ...draft, startTime: event.target.value })} />
            </label>
            <label htmlFor="studio-shift-end">Giờ kết thúc
              <input id="studio-shift-end" type="time" required disabled={locked} step="60" value={draft.endTime} onChange={(event) => setDraft({ ...draft, endTime: event.target.value })} />
            </label>
          </div>
          <label htmlFor="studio-shift-note">Ghi chú
            <input id="studio-shift-note" type="text" disabled={locked} maxLength={255} placeholder="Ví dụ: Mở quầy, hỗ trợ in vé…" value={draft.note} onChange={(event) => setDraft({ ...draft, note: event.target.value })} />
          </label>
        </div>
        {draftShift && !locked ? <p className="studio-calendar__note">Giờ mặc định của {draftShift.name}: {draftShift.startTime}–{draftShift.endTime}. Có thể điều chỉnh giờ bắt đầu và kết thúc.</p> : null}
        {validationError ? <p className="studio-calendar__error" role="alert">{validationError}</p> : null}
        {actionError ? <p className="studio-calendar__error" role="alert">{actionError}</p> : null}
        <footer className="studio-calendar__actions">
          {draft.assignmentId != null && !locked ? <button className="studio-button studio-shifts__danger" type="button" onClick={remove} disabled={busy}>{busy ? 'Đang xử lý…' : 'Xóa phân ca'}</button> : null}
          <button className="studio-button" type="button" onClick={closeDraft} disabled={busy}>{locked ? 'Đóng' : 'Hủy'}</button>
          {!locked ? <button className="studio-button studio-button--primary" type="submit" disabled={!canSave}>{busy ? 'Đang lưu…' : draft.assignmentId == null ? 'Lưu phân ca' : 'Lưu thay đổi'}</button> : null}
        </footer>
      </form> : null}
    </dialog>
  </section>
}
