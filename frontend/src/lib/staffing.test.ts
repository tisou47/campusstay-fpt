import { expect, test } from 'vitest'
import { shiftText, shiftsOn, weekLabel, weeksFrom } from './staffing'

test('a shift reads as its hours; one past midnight says it ends the next day', () => {
  expect(shiftText({ weekday: 1, startsAt: '08:00', endsAt: '16:00' })).toBe('08:00–16:00')
  expect(shiftText({ weekday: 7, startsAt: '22:00', endsAt: '06:00' })).toBe('22:00–06:00 (hôm sau)')
})

test('the shifts of one weekday, earliest first', () => {
  const s = [{ weekday: 2, startsAt: '14:00', endsAt: '22:00' }, { weekday: 1, startsAt: '06:00', endsAt: '14:00' },
    { weekday: 2, startsAt: '06:00', endsAt: '14:00' }]
  expect(shiftsOn(s, 2).map((x) => x.startsAt)).toEqual(['06:00', '14:00'])
  expect(shiftsOn(s, 3)).toEqual([])
})

test('weeks move by seven days across months and years', () => {
  expect(weeksFrom('2026-12-28', 1)).toBe('2027-01-04')
  expect(weeksFrom('2026-12-07', -1)).toBe('2026-11-30')
  expect(weekLabel('2026-12-07')).toBe('07/12 – 13/12/2026')
})
