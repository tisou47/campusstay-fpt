import { describe, expect, test } from 'vitest'
import { formatOffset, formatVnd, formatZoned, termName } from './format'

describe('format', () => {
  test('formatVnd uses dots and the dong sign', () => {
    expect(formatVnd(1000000)).toMatch(/^1\.000\.000\s₫$/)
    expect(formatVnd('2500000')).toMatch(/^2\.500\.000\s₫$/)
  })

  test('termName joins season and year', () => {
    expect(termName('FALL', 2026)).toBe('Fall2026')
    expect(termName('SPRING', 2027)).toBe('Spring2027')
  })
})

describe('demo clock', () => {
  test('formatOffset says how far the demo clock is ahead', () => {
    expect(formatOffset(0)).toBe('không lệch')
    expect(formatOffset(3 * 86400)).toBe('+3 ngày')
    expect(formatOffset(3600)).toBe('+1 giờ')
    expect(formatOffset(90000)).toBe('+1 ngày 1 giờ')
    expect(formatOffset(-37 * 86400 - 3600)).toBe('-37 ngày 1 giờ')
  })

  test('formatZoned shows the business time zone, not the browser one', () => {
    expect(formatZoned('2026-12-09T07:30:00Z', 'Asia/Ho_Chi_Minh')).toBe('09/12/2026 14:30')
    expect(formatZoned('2026-12-09T17:05:00Z', 'Asia/Ho_Chi_Minh')).toBe('10/12/2026 00:05')
    // A tampered audit row may hold a date JavaScript cannot read; the page must still open.
    expect(formatZoned('+292278994-08-17T07:12:55.807Z', 'Asia/Ho_Chi_Minh')).toBe('+292278994-08-17T07:12:55.807Z')
  })
})

test('businessDay is the demo clock day in the business zone, not the browser day', async () => {
  const { businessDay } = await import('./format')
  expect(businessDay({ now: '2026-11-02T18:30:00Z', zone: 'Asia/Ho_Chi_Minh' })).toBe('2026-11-03')
  expect(businessDay({ now: '2027-01-19T01:00:00Z', zone: 'Asia/Ho_Chi_Minh' })).toBe('2027-01-19')
})
