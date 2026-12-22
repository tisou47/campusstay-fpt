import dayjs from 'dayjs'
import type { MyStay, TerminationDecision, TerminationReason } from '../api/types'
import type { Tone } from '../components/ui/StatusTag'

export const TERMINATION_REASON: Record<TerminationReason, string> = { DISCIPLINE: 'Kỷ luật', SCHOOL: 'Từ phía nhà trường' }

export const TERMINATION_STATUS: Record<TerminationDecision['status'], { label: string; tone: Tone }> = {
  OPEN: { label: 'Chờ rời', tone: 'warning' },
  OVERDUE: { label: 'Quá hạn', tone: 'error' },
  LEAVING: { label: 'Đang quyết toán', tone: 'info' },
  LEFT: { label: 'Đã rời', tone: 'neutral' },
  CANCELLED: { label: 'Đã hủy', tone: 'neutral' },
}

/** The decision this student still has to act on: none once they have checked out. */
export const mustLeave = (stays: MyStay[]) =>
  stays.find((s) => s.termination && (s.status === 'CHECKED_IN' || s.status === 'OVERSTAY'))?.termination ?? null
export const mustLeaveText = (t: NonNullable<MyStay['termination']>) => t.overdue
  ? 'Bạn đã quá hạn rời ký túc xá, hãy trả phòng ngay'
  : `Bạn phải rời ký túc xá trước hết ngày ${dayjs(t.leaveBy).format('DD/MM/YYYY')}`
