import { describe, expect, test } from 'vitest'
import { formatCountdown } from './countdown'

describe('formatCountdown', () => {
  test('days, then hh:mm:ss', () => {
    expect(formatCountdown(((2 * 24 + 3) * 3600 + 4 * 60 + 5) * 1000)).toBe('2 ngày 03:04:05')
    expect(formatCountdown((3600 + 1) * 1000)).toBe('01:00:01')
  })

  test('zero or past reads as ended', () => {
    expect(formatCountdown(0)).toBe('đã hết')
    expect(formatCountdown(-5000)).toBe('đã hết')
  })
})
