export const WEEKDAYS = ['Thứ 2', 'Thứ 3', 'Thứ 4', 'Thứ 5', 'Thứ 6', 'Thứ 7', 'Chủ nhật']

export const ATTENDANCE_STATUS_LABELS = {
  NOT_CHECKED_IN: 'Chưa chấm công',
  WORKING: 'Đang làm việc',
  COMPLETED: 'Đã hoàn thành',
  ABSENT: 'Vắng mặt',
}

const DAY_MS = 86_400_000
const MAX_RANGE_DAYS = 32
const TIME_PATTERN = /^([01]\d|2[0-3]):[0-5]\d$/

export function addDays(date, count) {
  return new Date(Date.parse(`${date}T00:00:00Z`) + count * DAY_MS).toISOString().slice(0, 10)
}

export function weekStart(date) {
  const weekday = new Date(`${date}T00:00:00Z`).getUTCDay()
  return addDays(date, -((weekday + 6) % 7))
}

export function weekDays(start) {
  return Array.from({ length: 7 }, (_, index) => addDays(start, index))
}

export function isValidDate(value) {
  if (typeof value !== 'string' || !/^\d{4}-\d{2}-\d{2}$/.test(value)) return false
  const parsed = Date.parse(`${value}T00:00:00Z`)
  return Number.isFinite(parsed) && new Date(parsed).toISOString().slice(0, 10) === value
}

export function toMinutes(time) {
  if (typeof time !== 'string' || !TIME_PATTERN.test(time)) return null
  const [hour, minute] = time.split(':').map(Number)
  return hour * 60 + minute
}

export function durationMinutes(startTime, endTime) {
  const start = toMinutes(startTime)
  const end = toMinutes(endTime)
  if (start == null || end == null || end <= start) return 0
  return end - start
}

export function formatMinutes(totalMinutes) {
  const value = Number(totalMinutes)
  if (!Number.isFinite(value) || value <= 0) return '0 phút'
  const hours = Math.floor(value / 60)
  const minutes = value % 60
  if (hours && minutes) return `${hours} giờ ${minutes} phút`
  if (hours) return `${hours} giờ`
  return `${minutes} phút`
}

export function validateDateRange(from, to, maxDays = MAX_RANGE_DAYS) {
  if (!isValidDate(from) || !isValidDate(to)) return 'Chọn đủ ngày bắt đầu và ngày kết thúc.'
  if (from > to) return 'Ngày bắt đầu không được sau ngày kết thúc.'
  const days = Math.round((Date.parse(`${to}T00:00:00Z`) - Date.parse(`${from}T00:00:00Z`)) / DAY_MS) + 1
  if (days > maxDays) return `Khoảng thời gian tối đa ${maxDays} ngày.`
  return ''
}

export function isAssignmentLocked(assignment) {
  return Boolean(assignment?.checkInAt)
}

export function shiftFor(shiftId, shifts) {
  return shifts.find((shift) => String(shift.id) === String(shiftId)) || null
}

/**
 * Kiểm tra dữ liệu phân ca ở client trước khi gọi API. Trả về chuỗi lỗi tiếng Việt
 * hoặc chuỗi rỗng khi hợp lệ. Backend vẫn là nơi quyết định cuối cùng.
 */
export function validateShiftDraft(draft, { shifts = [], assignments = [], excludeId = null } = {}) {
  if (!draft?.employeeId) return 'Chọn nhân viên cho ca làm.'
  if (!shiftFor(draft.shiftId, shifts)) return 'Chọn ca làm việc.'
  if (!isValidDate(draft.workDate)) return 'Ngày làm việc không hợp lệ.'
  const start = toMinutes(draft.startTime), end = toMinutes(draft.endTime)
  if (start == null || end == null || start >= end) return 'Giờ kết thúc phải sau giờ bắt đầu.'
  if (assignments.some((item) => String(item.employeeId) === String(draft.employeeId)
    && item.workDate === draft.workDate && String(item.shiftId) === String(draft.shiftId)
    && (excludeId == null || String(item.id) !== String(excludeId)))) {
    return 'Nhân viên đã được xếp vào ca này trong ngày.'
  }
  return ''
}
