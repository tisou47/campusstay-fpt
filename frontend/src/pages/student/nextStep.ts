import type { Invoice, MyStay, Registration } from '../../api/types'
import { mustLeave, mustLeaveText } from '../../lib/termination'
import { fmtDateTime } from './format'

export interface NextStep {
  title: string
  to: string
  action: string
}

/**
 * The one thing a student should do now (lát 29). A shorter mobile/lib/next_step.dart, most urgent first: a decision
 * to leave the dorm, a hold that expires, an overstay (fined by the day), money owed, the check-in, the wait for a room, an open window, the survey.
 */
export function nextStep(reg: Registration, invoices: Invoice[], stays: MyStay[], surveyDone: boolean): NextStep | null {
  const leave = mustLeave(stays)
  if (leave) return { title: mustLeaveText(leave), to: '/student/room', action: 'Xem phòng' }
  const current = reg.current
  if (current?.status === 'PENDING_PAYMENT') {
    return { title: `Thanh toán trước ${fmtDateTime(current.holdExpiresAt)}`, to: '/student/registration', action: 'Thanh toán' }
  }
  if (stays.some((s) => s.status === 'OVERSTAY')) {
    return { title: 'Bạn đang ở quá hạn, hãy trả phòng', to: '/student/room', action: 'Xem phòng' }
  }
  const owed = invoices.filter((i) => i.status === 'UNPAID' || i.status === 'PARTIALLY_PAID').length
  if (owed > 0) return { title: `Bạn còn ${owed} hóa đơn chưa trả`, to: '/student/invoices', action: 'Xem hóa đơn' }
  if (stays.some((s) => s.checkInAllowed)) return { title: 'Nhận phòng tại quầy KTX hoặc trên app', to: '/student/room', action: 'Xem phòng' }
  if (current?.status === 'PAID_WAITING_ALLOCATION') return { title: 'Đang chờ xếp phòng', to: '/student/room', action: 'Xem' }
  const { phase, renewal } = reg
  const renewing = phase === 'RENEWAL' && renewal?.eligible === true
  // The old bed cannot be kept: the renewal window still takes a new application, for the old room type only (BR-DK-03).
  const oldType = phase === 'RENEWAL' && renewal !== null && reg.roomTypes.some((t) => t.id === renewal.roomTypeId)
  const open = phase === 'REGISTRATION' || renewing || oldType
  if (open && reg.eligible && reg.creditScore >= reg.creditMinToRegister && !current && reg.phaseClosesAt) {
    const verb = renewing ? 'Gia hạn' : 'Đăng ký phòng'
    return { title: `${verb} trước ${fmtDateTime(reg.phaseClosesAt)}`, to: '/student/registration', action: verb }
  }
  if (!surveyDone) return { title: 'Làm khảo sát thói quen sinh hoạt', to: '/student/survey', action: 'Làm khảo sát' }
  return null
}
