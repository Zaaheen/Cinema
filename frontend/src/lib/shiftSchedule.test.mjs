import test from 'node:test'
import assert from 'node:assert/strict'
import { addDays, weekStart, weekDays, validateDateRange, validateShiftDraft, isAssignmentLocked } from './shiftSchedule.js'

const shifts = [{ id: 1, name: 'Ca sáng', startTime: '08:00', endTime: '13:00' }]
const draft = { employeeId: '7', shiftId: '1', workDate: '2026-12-21', startTime: '08:00', endTime: '13:00' }

test('week navigation and range limits match the schedule API', () => {
  assert.equal(weekStart('2026-12-23'), '2026-12-21')
  assert.equal(weekDays('2026-12-21')[6], '2026-12-27')
  assert.equal(validateDateRange('2026-12-01', addDays('2026-12-01', 31)), '')
  assert.ok(validateDateRange('2026-12-01', addDays('2026-12-01', 32)))
})

test('draft validates times and duplicate assignments while allowing an edit of the same assignment', () => {
  const assignments = [{ id: 9, employeeId: 7, shiftId: 1, workDate: draft.workDate }]
  assert.equal(validateShiftDraft(draft, { shifts, assignments, excludeId: 9 }), '')
  assert.ok(validateShiftDraft(draft, { shifts, assignments }))
  assert.ok(validateShiftDraft({ ...draft, endTime: '07:00' }, { shifts }))
  assert.equal(isAssignmentLocked({ checkInAt: '2026-12-21T01:00:00Z' }), true)
  assert.equal(isAssignmentLocked({ workDate: '2020-01-01' }), false)
})
