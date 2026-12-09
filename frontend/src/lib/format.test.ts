import { describe, expect, test } from 'vitest'
import { formatVnd, termName } from './format'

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
