import { createContext, useContext, useEffect, useState, type ReactNode } from 'react'
import { api } from '../api/client'
import { clearSession, getToken, saveSession } from './session'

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
  login(email: string, password: string): Promise<void>
  logout(): void
}

const AuthContext = createContext<AuthState | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null)
  const [loading, setLoading] = useState(() => getToken() !== null)

  useEffect(() => {
    if (!getToken()) return
    api<User>('/auth/me')
      .then(setUser)
      .catch(() => clearSession())
      .finally(() => setLoading(false))
  }, [])

  async function login(email: string, password: string) {
    const result = await api<LoginResult>('/auth/login', {
      method: 'POST',
      body: JSON.stringify({ email, password }),
    })
    saveSession(result.accessToken, result.expiresAt)
    setUser(result.user)
  }

  function logout() {
    clearSession()
    setUser(null)
  }

  return <AuthContext.Provider value={{ user, loading, login, logout }}>{children}</AuthContext.Provider>
}

export function useAuth(): AuthState {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider')
  return ctx
}
