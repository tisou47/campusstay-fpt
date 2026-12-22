import type { GuestStatus } from '../api/types'
import type { Tone } from '../components/ui/StatusTag'
import { formatZoned } from './format'

export const GUEST_STATUS: Record<GuestStatus, { label: string; tone: Tone }> = {
  NOT_ARRIVED: { label: 'Chưa tới', tone: 'neutral' },
  INSIDE: { label: 'Đang ở trong', tone: 'info' },
  OVERDUE: { label: 'Quá giờ', tone: 'error' },
  LEFT: { label: 'Đã ra', tone: 'success' },
  NO_SHOW: { label: 'Không đến', tone: 'warning' },
}

/** "09:00–11:00" in Vietnam time, whatever the browser's zone. */
export const slotTime = (s: { startsAt: string; endsAt: string }) =>
  `${formatZoned(s.startsAt, 'Asia/Ho_Chi_Minh').slice(11)}–${formatZoned(s.endsAt, 'Asia/Ho_Chi_Minh').slice(11)}`

/** A guest's name after the 90-day purge or the student's erasure. */
export const guestName = (name: string | null) => name ?? 'Đã xóa tên'
