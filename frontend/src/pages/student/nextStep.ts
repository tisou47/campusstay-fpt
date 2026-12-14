import type { Invoice, Registration } from '../../api/types'
import { fmtDateTime } from './format'

export interface NextStep {
  title: string
  to: string
  action: string
}

/**
 * The one thing a student should do now (lát 29). A shorter mobile/lib/next_step.dart: only what the web can do,
 * most urgent first: a hold that expires, money owed, the wait for a room, an open window, the survey.
 */
export function nextStep(reg: Registration, invoices: Invoice[], surveyDone: boolean): NextStep | null {
  const current = reg.current
  if (current?.status === 'PENDING_PAYMENT') {
    return { title: `Thanh toán trước ${fmtDateTime(current.holdExpiresAt)}`, to: '/student/registration', action: 'Thanh toán' }
  }
  const owed = invoices.filter((i) => i.status === 'UNPAID' || i.status === 'PARTIALLY_PAID').length
  if (owed > 0) return { title: `Bạn còn ${owed} hóa đơn chưa trả`, to: '/student/invoices', action: 'Xem hóa đơn' }
  if (current?.status === 'PAID_WAITING_ALLOCATION') return { title: 'Đang chờ xếp phòng', to: '/student/room', action: 'Xem' }
  const open = reg.phase === 'RENEWAL' ? reg.renewal !== null : reg.phase === 'REGISTRATION'
  if (open && reg.eligible && reg.creditScore >= reg.creditMinToRegister && !current && reg.phaseClosesAt) {
    const verb = reg.phase === 'RENEWAL' ? 'Gia hạn' : 'Đăng ký phòng'
    return { title: `${verb} trước ${fmtDateTime(reg.phaseClosesAt)}`, to: '/student/registration', action: verb }
  }
  if (!surveyDone) return { title: 'Làm khảo sát thói quen sinh hoạt', to: '/student/survey', action: 'Làm khảo sát' }
  return null
}
