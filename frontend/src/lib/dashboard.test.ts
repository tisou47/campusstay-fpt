import { describe, expect, test } from 'vitest'
import { barPercents, monthLabel, percent } from './dashboard'

describe('dashboard formatting', () => {
  test('percent has one decimal, Vietnamese comma', () => {
    expect(percent(66.7)).toBe('66,7%')
    expect(percent(0)).toBe('0,0%')
    expect(percent(100)).toBe('100,0%')
  })

  test('monthLabel', () => {
    expect(monthLabel('2026-10')).toBe('T10/2026')
    expect(monthLabel('2027-01')).toBe('T1/2027')
  })

  test('barPercents scales to the largest month, negatives at 0', () => {
    expect(barPercents([0, 50, 100])).toEqual([0, 50, 100])
    expect(barPercents([-20, 10])).toEqual([0, 100])
    expect(barPercents([0, 0])).toEqual([0, 0])
  })
})
