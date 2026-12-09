import { useEffect, useRef, useState } from 'react'

const pad = (n: number) => String(n).padStart(2, '0')

/** 183845000 → "2 ngày 03:04:05"; zero or less → "đã hết". */
export function formatCountdown(ms: number): string {
  if (ms <= 0) return 'đã hết'
  const total = Math.floor(ms / 1000)
  const days = Math.floor(total / 86400)
  const hms = `${pad(Math.floor((total % 86400) / 3600))}:${pad(Math.floor((total % 3600) / 60))}:${pad(total % 60)}`
  return days > 0 ? `${days} ngày ${hms}` : hms
}

/** Server (business) time at fetch, and the browser time of that fetch (react-query's dataUpdatedAt). */
export interface ServerTime {
  now: string
  fetchedAt: number
}

/**
 * Milliseconds left until `target` by the server's clock, ticking every second. `onExpire` runs once when it reaches
 * zero while the page is open (not when it was already past), e.g. to reload what the deadline changes.
 */
export function useCountdown(target: string | null | undefined, server: ServerTime, onExpire?: () => void): number {
  const [tick, setTick] = useState(server.fetchedAt)
  useEffect(() => {
    const id = setInterval(() => setTick(Date.now()), 1000)
    return () => clearInterval(id)
  }, [])
  const serverNow = new Date(server.now).getTime() + Math.max(0, tick - server.fetchedAt)
  const left = target ? new Date(target).getTime() - serverNow : 0
  const wasRunning = useRef(false)
  useEffect(() => {
    if (left > 0) wasRunning.current = true
    else if (wasRunning.current) {
      wasRunning.current = false
      onExpire?.()
    }
  }, [left, onExpire])
  return left
}
