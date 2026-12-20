import { apiClient } from './client'
import { getAdminStaff } from './adminStaff'

const types = [
  { id: 1, code: 'MORNING', name: 'Ca sáng', startTime: '08:00', endTime: '13:00' },
  { id: 2, code: 'AFTERNOON', name: 'Ca chiều', startTime: '13:00', endTime: '18:00' },
  { id: 3, code: 'EVENING', name: 'Ca tối', startTime: '18:00', endTime: '23:00' },
]
const statuses = { NOT_STARTED: 'NOT_CHECKED_IN', CHECKED_IN: 'WORKING', CHECKED_OUT: 'COMPLETED' }

function assignment(row) {
  return {
    ...row,
    employeeName: row.employeeFullName,
    shiftId: types.find((type) => type.code === row.shiftType)?.id,
    shiftName: row.shiftLabel,
    startTime: row.startTime?.slice(0, 5),
    endTime: row.endTime?.slice(0, 5),
    attendanceStatus: statuses[row.attendanceStatus] || row.attendanceStatus,
    workedMinutes: row.checkInAt ? row.workedMinutes : null,
  }
}

async function activeEmployees(signal) {
  const first = await getAdminStaff({ status: 'ACTIVE', page: 0, size: 100, signal })
  const rest = await Promise.all(Array.from({ length: Math.max(0, first.totalPages - 1) }, (_, index) =>
    getAdminStaff({ status: 'ACTIVE', page: index + 1, size: 100, signal })))
  return [first, ...rest].flatMap((page) => page.content || [])
}

export async function getAdminShiftSchedule(weekStart, { signal } = {}) {
  const end = new Date(`${weekStart}T00:00:00Z`)
  end.setUTCDate(end.getUTCDate() + 6)
  const [response, employees] = await Promise.all([
    apiClient.get('/admin/staff-shifts', { params: { fromDate: weekStart, toDate: end.toISOString().slice(0, 10) }, signal }),
    activeEmployees(signal),
  ])
  return { shifts: types, employees, assignments: (response.data.data.shifts || []).map(assignment) }
}

function payload(value) {
  const type = types.find((item) => String(item.id) === String(value.shiftId))
  return {
    ...(value.employeeId ? { employeeId: value.employeeId } : {}),
    workDate: value.workDate, shiftType: type?.code,
    startTime: value.startTime, endTime: value.endTime, note: value.note,
  }
}

export async function createShiftAssignment(value) {
  return (await apiClient.post('/admin/staff-shifts', payload(value))).data.data
}

export async function updateShiftAssignment(id, value) {
  const body = payload({ ...value, employeeId: undefined })
  return (await apiClient.put(`/admin/staff-shifts/${id}`, body)).data.data
}

export async function deleteShiftAssignment(id) {
  return (await apiClient.delete(`/admin/staff-shifts/${id}`)).data
}

export async function getAdminShiftAttendance({ from, to }, { signal } = {}) {
  const { data } = await apiClient.get('/admin/staff-shifts', { params: { fromDate: from, toDate: to }, signal })
  const rows = (data.data.shifts || []).map(assignment)
  const count = (status) => rows.filter((row) => row.attendanceStatus === status).length
  return {
    fromDate: data.data.fromDate, toDate: data.data.toDate, assignments: rows,
    summary: {
      totalAssignments: rows.length, checkedIn: count('WORKING') + count('COMPLETED'),
      working: count('WORKING'), completed: count('COMPLETED'), notCheckedIn: count('NOT_CHECKED_IN'),
      totalWorkedMinutes: rows.reduce((sum, row) => sum + (row.workedMinutes || 0), 0),
    },
  }
}
