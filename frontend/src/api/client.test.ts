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

describe('api requests', () => {
  afterEach(() => vi.unstubAllGlobals())

  test('wrong OTP (401 from verify) does not redirect', async () => {
    const assign = vi.fn()
    vi.stubGlobal('location', { assign })
    vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify({ code: 'INVALID_OTP', message: 'x' }), { status: 401 })))
    await expect(api('/auth/otp/verify', { method: 'POST', body: '{}' })).rejects.toThrow()
    expect(assign).not.toHaveBeenCalled()
  })

  test('file uploads keep the browser multipart content type', async () => {
    const fetchMock = vi.fn(async (_url: string, _init: RequestInit) => new Response('{}', { status: 200 }))
    vi.stubGlobal('fetch', fetchMock)
    await api('/admin/students/import', { method: 'POST', body: new FormData() })
    expect(new Headers(fetchMock.mock.calls[0][1].headers).has('Content-Type')).toBe(false)
  })
})
