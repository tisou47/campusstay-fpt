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

// A 401 from these is "wrong password / wrong code", not "session gone".
// A wrong current password on change-password is also not "session gone".
const LOGIN_PATHS = ['/auth/login', '/auth/otp/verify', '/auth/change-password']

async function send(path: string, init: RequestInit): Promise<Response> {
  const headers = new Headers(init.headers)
  // FormData sets its own multipart Content-Type (with the boundary).
  if (init.body && !(init.body instanceof FormData) && !headers.has('Content-Type'))
    headers.set('Content-Type', 'application/json')
  const token = getToken()
  if (token) headers.set('Authorization', `Bearer ${token}`)

  const res = await fetch(`/api/v1${path}`, { ...init, headers })

  // Any 401 means the session is gone (also when it expired locally and no token was sent),
  // except the login calls themselves.
  if (res.status === 401 && !LOGIN_PATHS.includes(path)) {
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
  return res
}

export async function api<T>(path: string, init: RequestInit = {}): Promise<T> {
  const res = await send(path, init)
  return (res.status === 204 ? undefined : await res.json()) as T
}

/** Saves a file the API returns (it needs the auth header, so a plain link would not work). */
export async function download(path: string, filename: string): Promise<void> {
  const blob = await (await send(path, {})).blob()
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = filename
  a.click()
  URL.revokeObjectURL(url)
}

/** An object URL for a file the API serves only with the auth header (inspection photos). Revoke it when done. */
export async function blobUrl(path: string): Promise<string> {
  return URL.createObjectURL(await (await send(path, {})).blob())
}
