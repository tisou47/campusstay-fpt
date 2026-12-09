import { useEffect, useMemo, useState } from 'react'

const pad = (n: number) => String(n).padStart(2, '0')

/** 183845000 → "2 ngày 03:04:05"; zero or less → "đã hết". */
export function formatCountdown(ms: number): string {
  if (ms <= 0) return 'đã hết'
  const total = Math.floor(ms / 1000)
  const days = Math.floor(total / 86400)
  const hms = `${pad(Math.floor((total % 86400) / 3600))}:${pad(Math.floor((total % 3600) / 60))}:${pad(total % 60)}`
  return days > 0 ? `${days} ngày ${hms}` : hms
}

/**
 * Milliseconds left until `target`, ticking every second. `serverNow` is the server's (business) time at fetch,
 * so the count follows the server clock rather than the browser's.
 */
export function useCountdown(target: string | null | undefined, serverNow: string | undefined): number {
  const offset = useMemo(() => (serverNow ? new Date(serverNow).getTime() - Date.now() : 0), [serverNow])
  const [now, setNow] = useState(() => Date.now())
  useEffect(() => {
    const id = setInterval(() => setNow(Date.now()), 1000)
    return () => clearInterval(id)
  }, [])
  return target ? new Date(target).getTime() - (now + offset) : 0
}
