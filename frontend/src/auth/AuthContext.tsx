import { useQueryClient } from '@tanstack/react-query'
import { createContext, useContext, useEffect, useState, type ReactNode } from 'react'
import { api } from '../api/client'
import { clearSession, getToken, saveSession } from './session'
import { isSessionInvalid } from './sessionErrors'

export type Role = 'STUDENT' | 'DORM_STAFF' | 'DORM_MANAGER' | 'ACCOUNTANT' | 'SUPER_ADMIN'
export interface User {
  id: number
  email: string
  roles: Role[]
  /** Logged in with a temporary password: only the change-password screen works until it is changed. */
  passwordChangeRequired: boolean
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
  /** Needs the current password; the server answers with a fresh token, every other session ends. */
  changePassword(currentPassword: string, newPassword: string): Promise<void>
  /** Ends every session of this account, on every device, then this one. */
  logoutAll(): Promise<void>
  logout(): void
}

const AuthContext = createContext<AuthState | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient()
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

  async function changePassword(currentPassword: string, newPassword: string) {
    start(await api<LoginResult>('/auth/change-password', { method: 'POST', body: JSON.stringify({ currentPassword, newPassword }) }))
  }

  async function logoutAll() {
    await api('/auth/logout-all', { method: 'POST' })
    logout()
  }

  function logout() {
    clearSession()
    setUser(null)
    // Keys like ['me', …] are the same for everyone: the next person on this tab must not see this one's data.
    queryClient.clear()
  }

  return <AuthContext.Provider value={{ user, loading, unreachable, login, requestOtp, verifyOtp, changePassword, logoutAll, logout }}>{children}</AuthContext.Provider>
}

export function useAuth(): AuthState {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider')
  return ctx
}
