import type { TerminationDecision, TerminationReason } from '../api/types'
import type { Tone } from '../components/ui/StatusTag'

export const TERMINATION_REASON: Record<TerminationReason, string> = { DISCIPLINE: 'Kỷ luật', SCHOOL: 'Từ phía nhà trường' }

export const TERMINATION_STATUS: Record<TerminationDecision['status'], { label: string; tone: Tone }> = {
  OPEN: { label: 'Chờ rời', tone: 'warning' },
  OVERDUE: { label: 'Quá hạn', tone: 'error' },
  LEAVING: { label: 'Đang quyết toán', tone: 'info' },
  LEFT: { label: 'Đã rời', tone: 'neutral' },
  CANCELLED: { label: 'Đã hủy', tone: 'neutral' },
}
