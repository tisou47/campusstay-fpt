import { describe, expect, test } from 'vitest'
import { ApiErrorResponse } from '../api/client'
import { isSessionInvalid } from './sessionErrors'

describe('isSessionInvalid', () => {
  test('401 ends the session', () => {
    expect(isSessionInvalid(new ApiErrorResponse(401, 'UNAUTHORIZED', 'x', null))).toBe(true)
  })

  test('server error keeps the session', () => {
    expect(isSessionInvalid(new ApiErrorResponse(500, 'INTERNAL_ERROR', 'x', null))).toBe(false)
  })

  test('network failure keeps the session', () => {
    expect(isSessionInvalid(new TypeError('Failed to fetch'))).toBe(false)
  })
})
