import type { Role } from '../auth/AuthContext'

/** Students use the /student portal; every other role uses the staff screens. */
export function homeOf(user: { roles: Role[] }): string {
  return user.roles.includes('STUDENT') ? '/student' : '/'
}
