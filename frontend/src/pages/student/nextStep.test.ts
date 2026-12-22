import { expect, test } from 'vitest'
import type { Application, Invoice, MyStay, Registration } from '../../api/types'
import { fmtDateTime } from './format'
import { nextStep } from './nextStep'

const REG = {
  now: '2026-11-06T01:00:00Z', term: { id: 2, name: 'Spring2027' }, phase: 'CLOSED', phaseClosesAt: null, nextOpensAt: null,
  eligible: true, renewal: null, roomTypes: [], current: null, surveyDone: true, creditScore: 100, creditMinToRegister: 50,
} as unknown as Registration
const app = (status: Application['status']) =>
  ({ id: 1, status, holdExpiresAt: '2026-11-06T03:00:00Z' }) as unknown as Application
const inv = (status: Invoice['status']) => ({ id: 1, status }) as unknown as Invoice
const stay = (status: MyStay['status'], checkInAllowed = false): MyStay =>
  ({ bookingId: 1, termName: 'Spring2027', status, checkInAllowed, moveInOn: '2027-01-04', checkInDeadline: null, lateCheckIn: null, termination: null })

test('1. đơn chờ thanh toán: thanh toán trước hạn giữ chỗ', () => {
  expect(nextStep({ ...REG, current: app('PENDING_PAYMENT') }, [], [], true))
    .toEqual({ title: `Thanh toán trước ${fmtDateTime('2026-11-06T03:00:00Z')}`, to: '/student/registration', action: 'Thanh toán' })
})

test('chờ thanh toán đứng trước hóa đơn nợ', () => {
  expect(nextStep({ ...REG, current: app('PENDING_PAYMENT') }, [inv('UNPAID')], [], true)?.action).toBe('Thanh toán')
})

test('2. hóa đơn chưa trả hoặc trả một phần', () => {
  expect(nextStep(REG, [inv('UNPAID'), inv('PARTIALLY_PAID'), inv('PAID'), inv('CANCELLED')], [], true))
    .toEqual({ title: 'Bạn còn 2 hóa đơn chưa trả', to: '/student/invoices', action: 'Xem hóa đơn' })
})

test('3. đã trả, chờ xếp phòng', () => {
  expect(nextStep({ ...REG, current: app('PAID_WAITING_ALLOCATION') }, [], [], true))
    .toEqual({ title: 'Đang chờ xếp phòng', to: '/student/room', action: 'Xem' })
})

test('4. đợt đăng ký đang mở, chưa có đơn', () => {
  const reg = { ...REG, phase: 'REGISTRATION', phaseClosesAt: '2026-12-20T10:00:00Z' } as Registration
  expect(nextStep(reg, [], [], true))
    .toEqual({ title: `Đăng ký phòng trước ${fmtDateTime('2026-12-20T10:00:00Z')}`, to: '/student/registration', action: 'Đăng ký phòng' })
})

test('4. đợt gia hạn chỉ là việc của người có thông tin gia hạn', () => {
  const reg = { ...REG, phase: 'RENEWAL', phaseClosesAt: '2026-11-05T10:00:00Z' } as Registration
  expect(nextStep(reg, [], [], true)).toBeNull()
  expect(nextStep({ ...reg, renewal: { eligible: true } } as Registration, [], [], true))
    .toEqual({ title: `Gia hạn trước ${fmtDateTime('2026-11-05T10:00:00Z')}`, to: '/student/registration', action: 'Gia hạn' })
})

test('4. không đủ điều kiện học tập thì không nhắc đăng ký', () => {
  expect(nextStep({ ...REG, phase: 'REGISTRATION', eligible: false } as Registration, [], [], true)).toBeNull()
})

test('5. chưa làm khảo sát', () => {
  expect(nextStep(REG, [], [], false))
    .toEqual({ title: 'Làm khảo sát thói quen sinh hoạt', to: '/student/survey', action: 'Làm khảo sát' })
})

test('6. không có việc gì', () => {
  expect(nextStep(REG, [], [], true)).toBeNull()
})

test('4. điểm uy tín dưới mức thì không nhắc đăng ký hay gia hạn (nút đó đang khóa)', () => {
  const reg = { ...REG, phase: 'RENEWAL', phaseClosesAt: '2026-11-05T10:00:00Z', renewal: { eligible: true }, creditScore: 45 } as Registration
  expect(nextStep(reg, [], [], true)).toBeNull()
})

// Review lát 29.
test('ở quá hạn đứng trước hóa đơn nợ', () => {
  expect(nextStep(REG, [inv('UNPAID')], [stay('OVERSTAY')], true))
    .toEqual({ title: 'Bạn đang ở quá hạn, hãy trả phòng', to: '/student/room', action: 'Xem phòng' })
})

test('tới ngày nhận phòng: nhắc sau hóa đơn nợ; chưa tới ngày thì chưa nhắc', () => {
  expect(nextStep(REG, [], [stay('ASSIGNED', true)], true))
    .toEqual({ title: 'Nhận phòng tại quầy KTX hoặc trên app', to: '/student/room', action: 'Xem phòng' })
  expect(nextStep(REG, [inv('UNPAID')], [stay('ASSIGNED', true)], true)?.action).toBe('Xem hóa đơn')
  expect(nextStep(REG, [], [stay('ASSIGNED')], true)).toBeNull()
})

test('giường cũ không gia hạn được: mời đăng ký cùng loại phòng nếu còn mở, không thì không nhắc', () => {
  const reg = { ...REG, phase: 'RENEWAL', phaseClosesAt: '2026-11-05T10:00:00Z', renewal: { eligible: false, roomTypeId: 1 } } as Registration
  expect(nextStep(reg, [], [], true)).toBeNull()
  expect(nextStep({ ...reg, roomTypes: [{ id: 1 }] } as Registration, [], [], true)?.action).toBe('Đăng ký phòng')
})

test('quyết định rời ký túc xá đứng trước mọi việc, tới khi đã trả phòng', () => {
  const decided = (status: MyStay['status'], overdue: boolean): MyStay =>
    ({ ...stay(status), termination: { reason: 'DISCIPLINE', note: 'Vi phạm nội quy', leaveBy: '2026-11-10', overdue } })
  expect(nextStep({ ...REG, current: app('PENDING_PAYMENT') }, [inv('UNPAID')], [decided('CHECKED_IN', false)], true))
    .toEqual({ title: 'Bạn phải rời ký túc xá trước hết ngày 10/11/2026', to: '/student/room', action: 'Xem phòng' })
  for (const s of ['CHECKED_IN', 'OVERSTAY'] as const) {
    expect(nextStep(REG, [], [decided(s, true)], true)?.title).toBe('Bạn đã quá hạn rời ký túc xá, hãy trả phòng ngay')
  }
  for (const s of ['CHECKOUT_PENDING', 'CHECKOUT_REVIEW'] as const) {
    expect(nextStep(REG, [inv('UNPAID')], [decided(s, false)], true)?.action).toBe('Xem hóa đơn')
  }
})
