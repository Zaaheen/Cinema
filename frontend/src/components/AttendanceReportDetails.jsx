import { cinemaTime } from '../lib/showtimeSchedule'
import { ATTENDANCE_STATUS_LABELS, formatMinutes } from '../lib/shiftSchedule'
import '../styles/attendance-report.css'

const dateLabel = new Intl.DateTimeFormat('vi-VN', {
  weekday: 'long', day: '2-digit', month: '2-digit', year: 'numeric', timeZone: 'UTC',
})

function formatDate(date) {
  return dateLabel.format(new Date(`${date}T00:00:00Z`))
}

function groupByDate(rows) {
  const groups = new Map()
  for (const row of rows) {
    if (!groups.has(row.workDate)) groups.set(row.workDate, [])
    groups.get(row.workDate).push(row)
  }
  return [...groups.entries()].sort(([first], [second]) => first.localeCompare(second))
}

function Status({ row }) {
  const status = String(row.attendanceStatus || '').toLowerCase()
  const details = []
  if (row.checkInAt) {
    if (row.workedMinutes != null) details.push(`Đã làm ${formatMinutes(row.workedMinutes)}`)
    if (row.lateMinutes > 0) details.push(`Muộn ${row.lateMinutes} phút`)
    if (row.earlyLeaveMinutes > 0) details.push(`Về sớm ${row.earlyLeaveMinutes} phút`)
  }
  return <div className="attendance-status">
    <span className={`attendance-status__badge attendance-status__badge--${status}`}>
      <span className="attendance-status__dot" aria-hidden="true" />
      {ATTENDANCE_STATUS_LABELS[row.attendanceStatus] || row.attendanceStatus}
    </span>
    {details.length ? <span className="attendance-status__details">{details.join(' · ')}</span> : null}
  </div>
}

function TimeValue({ value }) {
  return value ? cinemaTime(value) : <span className="attendance-empty-time" aria-label="Chưa có dữ liệu">—</span>
}

export function AttendanceReportDetails({ summary, rows, from, to }) {
  const groups = groupByDate(rows)
  const metrics = [
    { label: 'Tổng phân ca', value: summary.totalAssignments },
    { label: 'Đã chấm công', value: summary.checkedIn, detail: `${summary.working} đang làm · ${summary.completed} hoàn thành` },
    { label: 'Chưa chấm công', value: summary.notCheckedIn },
    { label: 'Thời gian đã làm', value: formatMinutes(summary.totalWorkedMinutes) },
  ]

  return <>
    <div className="attendance-summary" aria-label="Tổng hợp chấm công">
      {metrics.map((metric) => <div className="attendance-summary__item" key={metric.label}>
        <span>{metric.label}</span>
        <strong>{metric.value}</strong>
        {metric.detail ? <small>{metric.detail}</small> : null}
      </div>)}
    </div>
    {rows.length ? <>
      <div className="attendance-report__table-wrap">
        <table className="attendance-report__table">
          <caption className="visually-hidden">Chi tiết chấm công từ {from} đến {to}</caption>
          <thead><tr>
            <th scope="col">Nhân viên</th><th scope="col">Ca làm</th>
            <th scope="col">Check-in</th><th scope="col">Check-out</th><th scope="col">Trạng thái</th>
          </tr></thead>
          {groups.map(([date, items]) => <tbody key={date}>
            <tr className="attendance-report__date-row"><th scope="rowgroup" colSpan={5}>
              <span>{formatDate(date)}</span><small>{items.length} phân ca</small>
            </th></tr>
            {items.map((row) => <tr key={row.id}>
              <td className="attendance-report__name">{row.employeeName || row.employeeUsername}</td>
              <td><span>{row.shiftName}</span><small className="attendance-report__time">{row.startTime}–{row.endTime}</small></td>
              <td><TimeValue value={row.checkInAt} /></td>
              <td><TimeValue value={row.checkOutAt} /></td>
              <td><Status row={row} /></td>
            </tr>)}
          </tbody>)}
        </table>
      </div>
      <div className="attendance-report__mobile">
        {groups.map(([date, items]) => <section className="attendance-report__day" key={date}>
          <h4>{formatDate(date)} <small>{items.length} phân ca</small></h4>
          {items.map((row) => <article className="attendance-report__card" key={row.id}>
            <div><strong>{row.employeeName || row.employeeUsername}</strong><Status row={row} /></div>
            <p>{row.shiftName} · {row.startTime}–{row.endTime}</p>
            <dl><div><dt>Check-in</dt><dd><TimeValue value={row.checkInAt} /></dd></div>
              <div><dt>Check-out</dt><dd><TimeValue value={row.checkOutAt} /></dd></div></dl>
          </article>)}
        </section>)}
      </div>
    </> : <p className="attendance-report__empty">Không có phân ca trong khoảng ngày này.</p>}
  </>
}
