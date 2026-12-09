// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import { api } from './client'

describe('api 401 handling', () => {
  const assign = vi.fn()

  beforeEach(() => {
    sessionStorage.clear()
    assign.mockReset()
    vi.stubGlobal('location', { assign })
    vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify({ code: 'UNAUTHORIZED', message: 'x' }), { status: 401 })))
  })
  afterEach(() => vi.unstubAllGlobals())

  test('401 after the session expired locally redirects to login', async () => {
    await expect(api('/auth/me')).rejects.toThrow()
    expect(assign).toHaveBeenCalledWith('/login')
  })

  test('401 from the login call itself does not redirect', async () => {
    await expect(api('/auth/login', { method: 'POST', body: '{}' })).rejects.toThrow()
    expect(assign).not.toHaveBeenCalled()
  })
})
