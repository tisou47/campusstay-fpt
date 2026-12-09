import { createContext, useContext, useEffect, useState, type ReactNode } from 'react'
import { api } from '../api/client'
import { clearSession, getToken, saveSession } from './session'
import { isSessionInvalid } from './sessionErrors'

export type Role = 'STUDENT' | 'DORM_STAFF' | 'DORM_MANAGER' | 'ACCOUNTANT' | 'SUPER_ADMIN'
export interface User {
  id: number
  email: string
  roles: Role[]
}
interface LoginResult {
  accessToken: string
  expiresAt: string
  user: User
}
interface AuthState {
  user: User | null
  loading: boolean
  // /me failed for a reason other than 401 (server down, network): keep the session, offer a retry.
  unreachable: boolean
  login(email: string, password: string): Promise<void>
  /** Mails a code if the MSSV exists (the answer never says whether it does). */
  requestOtp(studentCode: string): Promise<void>
  verifyOtp(studentCode: string, code: string): Promise<void>
  logout(): void
}

const AuthContext = createContext<AuthState | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null)
  const [loading, setLoading] = useState(() => getToken() !== null)
  const [unreachable, setUnreachable] = useState(false)

  useEffect(() => {
    if (!getToken()) return
    api<User>('/auth/me')
      .then(setUser)
      .catch((err) => (isSessionInvalid(err) ? clearSession() : setUnreachable(true)))
      .finally(() => setLoading(false))
  }, [])

  function start(result: LoginResult) {
    saveSession(result.accessToken, result.expiresAt)
    setUser(result.user)
  }

  async function login(email: string, password: string) {
    start(await api<LoginResult>('/auth/login', { method: 'POST', body: JSON.stringify({ email, password }) }))
  }

  async function requestOtp(studentCode: string) {
    await api('/auth/otp/request', { method: 'POST', body: JSON.stringify({ studentCode }) })
  }

  async function verifyOtp(studentCode: string, code: string) {
    start(await api<LoginResult>('/auth/otp/verify', { method: 'POST', body: JSON.stringify({ studentCode, code }) }))
  }

  function logout() {
    clearSession()
    setUser(null)
  }

  return <AuthContext.Provider value={{ user, loading, unreachable, login, requestOtp, verifyOtp, logout }}>{children}</AuthContext.Provider>
}

export function useAuth(): AuthState {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider')
  return ctx
}
