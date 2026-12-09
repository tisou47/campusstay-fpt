import { useAuth, type Role } from './AuthContext'

/** UI hint only (hides buttons); the backend enforces every permission. */
export function useHasRole(...roles: Role[]): boolean {
  const { user } = useAuth()
  return roles.some((r) => user?.roles.includes(r) ?? false)
}
