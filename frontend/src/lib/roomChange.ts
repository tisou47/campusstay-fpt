import type { RoomChangeKind, RoomChangeStatus } from '../api/types'
import type { Tone } from '../components/ui/StatusTag'
import { formatVnd } from './format'

export const KINDS: RoomChangeKind[] = ['MOVE', 'SWAP']
export const STATUSES: RoomChangeStatus[] = ['INVITED', 'PENDING', 'APPROVED', 'REJECTED', 'DECLINED', 'EXPIRED', 'CANCELLED']

const KIND: Record<string, string> = { MOVE: 'Chuyển phòng', SWAP: 'Hoán đổi' }
const STATUS: Record<string, [string, Tone]> = {
  INVITED: ['Chờ người được mời đồng ý', 'info'],
  PENDING: ['Chờ duyệt', 'warning'],
  APPROVED: ['Đã đổi', 'success'],
  REJECTED: ['Bị từ chối', 'error'],
  DECLINED: ['Lời mời bị từ chối', 'neutral'],
  EXPIRED: ['Hết hạn', 'neutral'],
  CANCELLED: ['Đã hủy', 'neutral'],
}

export const kindLabel = (k: string) => KIND[k] ?? k
export const statusLabel = (s: string) => STATUS[s]?.[0] ?? s
export const statusTone = (s: string): Tone => STATUS[s]?.[1] ?? 'neutral'

/** Price difference of a move: positive is billed (invoice due in 7 days), negative is refunded. */
export function diffText(diff: number): string {
  const d = Number(diff)
  if (d > 0) return `Thu thêm ${formatVnd(d)} (hóa đơn hạn 7 ngày)`
  if (d < 0) return `Hoàn ${formatVnd(-d)}`
  return 'Không chênh lệch'
}
