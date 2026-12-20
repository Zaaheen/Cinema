import { apiClient } from './client'
import { cinemaDate } from '../lib/showtimeSchedule'

const statuses = { NOT_STARTED: 'NOT_CHECKED_IN', CHECKED_IN: 'WORKING', CHECKED_OUT: 'COMPLETED' }

export async function getMyShifts({ from, to } = {}, { signal } = {}) {
  const { data } = await apiClient.get('/staff/shifts/me', { params: { fromDate: from, toDate: to }, signal })
  return {
    today: cinemaDate(),
    assignments: (data.data.shifts || []).map((row) => ({
      ...row, shiftName: row.shiftLabel, startTime: row.startTime?.slice(0, 5), endTime: row.endTime?.slice(0, 5),
      attendanceStatus: statuses[row.attendanceStatus] || row.attendanceStatus,
      workedMinutes: row.checkInAt ? row.workedMinutes : null,
    })),
  }
}

export async function checkInShift(id) {
  return (await apiClient.post(`/staff/shifts/${id}/check-in`)).data.data
}

export async function checkOutShift(id) {
  return (await apiClient.post(`/staff/shifts/${id}/check-out`)).data.data
}
