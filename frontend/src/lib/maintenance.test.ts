import { expect, test } from 'vitest'
import { categoryLabel, CATEGORIES, eventLabel, statusLabel, statusTone, STATUSES, urgencyLabel } from './maintenance'

test('names each status, category and urgency in Vietnamese', () => {
  expect(statusLabel('RESOLVED')).toBe('Chờ xác nhận')
  expect(statusLabel('CLOSED')).toBe('Hoàn tất')
  expect(categoryLabel('PLUMBING')).toBe('Nước / vệ sinh')
  expect(urgencyLabel('URGENT')).toBe('Khẩn')
  expect(eventLabel('AUTO_CLOSED')).toBe('Tự đóng vì quá hạn xác nhận')
})

test('every code the backend uses has a label and a tone', () => {
  expect(STATUSES).toEqual(['OPEN', 'IN_PROGRESS', 'RESOLVED', 'CLOSED', 'CANCELLED'])
  expect(CATEGORIES).toEqual(['ELECTRICAL', 'PLUMBING', 'FURNITURE', 'OTHER'])
  for (const s of STATUSES) {
    expect(statusLabel(s)).not.toBe(s)
    expect(statusTone(s)).toBeTruthy()
  }
  for (const c of CATEGORIES) expect(categoryLabel(c)).not.toBe(c)
  for (const k of ['CREATED', 'TAKEN', 'ASSIGNED', 'NOTE', 'RESOLVED', 'CONFIRMED', 'REOPENED', 'CANCELLED', 'AUTO_CLOSED', 'DAMAGE_CONFIRMED', 'NOT_DAMAGED']) {
    expect(eventLabel(k)).not.toBe(k)
  }
})
