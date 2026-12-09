import { ApiErrorResponse } from '../api/client'

/** Only a 401 means the login is gone; a network error or a 5xx must not log the user out. */
export function isSessionInvalid(err: unknown): boolean {
  return err instanceof ApiErrorResponse && err.status === 401
}
