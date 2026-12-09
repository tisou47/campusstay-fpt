// sessionStorage (not localStorage): each browser tab keeps its own login, so a demo can run
// several roles side by side in different tabs.
const TOKEN_KEY = 'cs.token'
const EXPIRES_KEY = 'cs.expiresAt'

export function saveSession(token: string, expiresAt: string): void {
  sessionStorage.setItem(TOKEN_KEY, token)
  sessionStorage.setItem(EXPIRES_KEY, expiresAt)
}

export function getToken(): string | null {
  const token = sessionStorage.getItem(TOKEN_KEY)
  const expiresAt = sessionStorage.getItem(EXPIRES_KEY)
  if (!token || !expiresAt) return null
  if (Date.parse(expiresAt) <= Date.now()) {
    clearSession()
    return null
  }
  return token
}

export function clearSession(): void {
  sessionStorage.removeItem(TOKEN_KEY)
  sessionStorage.removeItem(EXPIRES_KEY)
}
