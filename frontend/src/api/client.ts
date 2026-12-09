import { clearSession, getToken } from '../auth/session'

export class ApiErrorResponse extends Error {
  readonly status: number
  readonly code: string
  readonly details: Record<string, unknown> | null

  constructor(status: number, code: string, message: string, details: Record<string, unknown> | null) {
    super(message)
    this.status = status
    this.code = code
    this.details = details
  }
}

export async function api<T>(path: string, init: RequestInit = {}): Promise<T> {
  const headers = new Headers(init.headers)
  if (init.body && !headers.has('Content-Type')) headers.set('Content-Type', 'application/json')
  const token = getToken()
  if (token) headers.set('Authorization', `Bearer ${token}`)

  const res = await fetch(`/api/v1${path}`, { ...init, headers })

  // Any 401 means the session is gone (also when it expired locally and no token was sent),
  // except the login call itself, whose 401 is just "wrong password".
  if (res.status === 401 && path !== '/auth/login') {
    clearSession()
    window.location.assign('/login')
  }
  if (!res.ok) {
    const body = await res.json().catch(() => null)
    throw new ApiErrorResponse(
      res.status,
      body?.code ?? 'HTTP_' + res.status,
      body?.message ?? 'Đã có lỗi xảy ra, vui lòng thử lại',
      body?.details ?? null,
    )
  }
  return (res.status === 204 ? undefined : await res.json()) as T
}
