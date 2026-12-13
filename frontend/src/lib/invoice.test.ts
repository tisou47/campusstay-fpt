import { expect, test } from 'vitest'
import { canWriteOff, shareLabels } from './invoice'

test('utility share labels follow the viewer', () => {
  expect(shareLabels('student')).toEqual({ nights: 'Số đêm của bạn', amount: 'Phần của bạn' })
  expect(shareLabels('staff')).toEqual({ nights: 'Số đêm của sinh viên', amount: 'Phần của sinh viên' })
})

test('only an open damage, overstay, utility or room-diff bill can be written off (lát 23)', () => {
  expect(canWriteOff({ kind: 'DAMAGE', status: 'UNPAID' })).toBe(true)
  expect(canWriteOff({ kind: 'UTILITY', status: 'PARTIALLY_PAID' })).toBe(true)
  expect(canWriteOff({ kind: 'REGISTRATION', status: 'UNPAID' })).toBe(false)
  expect(canWriteOff({ kind: 'OVERSTAY', status: 'PAID' })).toBe(false)
  expect(canWriteOff({ kind: 'ROOM_DIFF', status: 'CANCELLED' })).toBe(false)
})
