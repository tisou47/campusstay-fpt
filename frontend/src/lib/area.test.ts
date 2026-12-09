import { describe, expect, test } from 'vitest'
import { homeOf } from './area'

describe('homeOf', () => {
  test('students land on the student portal', () => {
    expect(homeOf({ roles: ['STUDENT'] })).toBe('/student')
  })

  test('staff land on the staff home', () => {
    expect(homeOf({ roles: ['DORM_MANAGER', 'ACCOUNTANT'] })).toBe('/')
  })
})
