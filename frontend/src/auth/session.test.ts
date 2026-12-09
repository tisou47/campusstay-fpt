// @vitest-environment jsdom
import { beforeEach, describe, expect, test } from 'vitest'
import { getToken, saveSession } from './session'

describe('session', () => {
  beforeEach(() => sessionStorage.clear())

  test('getToken returns null when nothing saved', () => {
    expect(getToken()).toBeNull()
  })

  test('getToken returns token before expiresAt', () => {
    saveSession('tok', new Date(Date.now() + 3_600_000).toISOString())
    expect(getToken()).toBe('tok')
  })

  test('getToken returns null and clears after expiresAt', () => {
    saveSession('tok', new Date(Date.now() - 1_000).toISOString())
    expect(getToken()).toBeNull()
    expect(sessionStorage.length).toBe(0)
  })
})
