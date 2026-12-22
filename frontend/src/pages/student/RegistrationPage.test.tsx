// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api } from '../../api/client'
import type { Application, Registration } from '../../api/types'
import { RegistrationPage } from './RegistrationPage'
import { fmtDateTime } from './format'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))

const LOW = 'Điểm uy tín của bạn là 45, dưới mức tối thiểu 50 để đăng ký ở KTX.'

const REG: Registration = {
  now: '2026-11-03T01:00:00Z',
  term: {
    id: 2, season: 'SPRING', year: 2027, code: 'SPRING_2027', name: 'Spring2027', startDate: '2027-01-04', endDate: '2027-04-30',
    renewalOpenAt: '2026-11-01T01:00:00Z', renewalCloseAt: '2026-11-05T10:00:00Z',
    registrationOpenAt: '2026-11-05T11:00:00Z', registrationCloseAt: '2026-12-20T10:00:00Z', status: 'OPEN',
    round2OpenAt: null, round2CloseAt: null, round2MoveInOn: null,
  },
  phase: 'RENEWAL', phaseClosesAt: '2026-11-05T10:00:00Z', nextOpensAt: '2026-11-05T11:00:00Z', eligible: true,
  renewal: { eligible: true, bedLabel: 'DOM_B-102 / B1', roomTypeId: 1, roomTypeName: 'Phòng 4 người', price: 2500000, reason: null },
  roomTypes: [], current: null, surveyDone: true, creditScore: 45, creditMinToRegister: 50,
  moveInOn: null,
}

let root: Root
beforeEach(() => {
  const media = { matches: false, addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {} }
  vi.stubGlobal('matchMedia', () => media)
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
})

async function render(reg: Registration) {
  vi.mocked(api).mockImplementation(async (path: string) => (path === '/me/registration' ? reg : []))
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient()}><App><MemoryRouter><RegistrationPage /></MemoryRouter></App></QueryClientProvider>))
  await vi.waitFor(() => expect(document.body.textContent).toContain('Spring2027'))
}

const button = (text: string) =>
  Array.from(document.querySelectorAll<HTMLButtonElement>('button')).find((b) => b.textContent?.replace(/\s/g, '') === text.replace(/\s/g, ''))

test('điểm thấp: báo lý do và khóa Gia hạn', async () => {
  await render(REG)
  expect(document.querySelector('.ant-alert-error')?.textContent).toContain(LOW)
  expect(button('Gia hạn')!.disabled).toBe(true)
})

test('đã có đơn thì không báo điểm thấp', async () => {
  const current = {
    id: 1, studentId: 1, studentCode: 'IA170012', fullName: 'Lê Thị Quỳnh', gender: 'FEMALE', termId: 2, termName: 'Spring2027',
    type: 'RENEWAL', roomTypeId: 1, roomTypeCode: 'R4', roomTypeName: 'Phòng 4 người', price: 2500000, bedLabel: 'DOM_B-102 / B1',
    status: 'PAID_WAITING_ALLOCATION', holdExpiresAt: null, paidAt: '2026-11-02T01:00:00Z', createdAt: '2026-11-02T01:00:00Z',
    groupCode: null, cancelReason: null, cancelledAt: null, note: null, group: null,
  } as unknown as Application
  await render({ ...REG, current })
  expect(document.body.textContent).not.toContain(LOW)
})

test('điểm đủ thì không báo', async () => {
  await render({ ...REG, creditScore: 50 })
  expect(document.body.textContent).not.toContain('Điểm uy tín của bạn')
  expect(button('Gia hạn')!.disabled).toBe(false)
})

// Lát 29.
const NOT_RENEWABLE = { ...REG.renewal!, eligible: false, reason: 'phòng cũ chuyển sang bảo trì' }
const ROOM_TYPE = { id: 1, code: 'R4', name: 'Phòng 4 người', capacity: 4, hasAirConditioner: false, description: null, price: 2500000, remaining: 3 }

test('dòng 19: gia hạn không được, loại cũ không có giá kỳ mới: ẩn nút, ghi ngày mở đăng ký mới', async () => {
  await render({ ...REG, creditScore: 80, renewal: NOT_RENEWABLE, roomTypes: [{ ...ROOM_TYPE, id: 9 }] })
  expect(button('Đăng ký loại phòng khác')).toBeUndefined()
  expect(document.body.textContent).toContain(`Đăng ký mới mở lúc ${fmtDateTime(REG.term!.registrationOpenAt!)}`)
})

test('dòng 19: loại cũ còn giá thì vẫn có nút và bấm ra đúng loại đó', async () => {
  await render({ ...REG, creditScore: 80, renewal: NOT_RENEWABLE, roomTypes: [ROOM_TYPE, { ...ROOM_TYPE, id: 9, name: 'Phòng 8 người' }] })
  await act(async () => button('Đăng ký loại phòng khác')!.click())
  expect(document.body.textContent).toContain('Phòng 4 người')
  expect(document.body.textContent).not.toContain('Phòng 8 người')
  expect(button('Giữ chỗ')).toBeDefined()
})

test('dòng 20: đóng hộp giữ chỗ rồi mở lại thì về "Không theo nhóm", ô mã trống', async () => {
  await render({ ...REG, phase: 'REGISTRATION', renewal: null, creditScore: 80, roomTypes: [ROOM_TYPE] })
  await act(async () => button('Giữ chỗ')!.click())
  const radio = (label: string) =>
    Array.from(document.querySelectorAll<HTMLLabelElement>('.ant-modal label.ant-radio-wrapper')).find((l) => l.textContent === label)!
  await vi.waitFor(() => expect(radio('Vào nhóm bằng mã')).toBeDefined())
  await act(async () => radio('Vào nhóm bằng mã').click())
  const code = document.querySelector<HTMLInputElement>('.ant-modal input[placeholder="Mã 6 ký tự"]')!
  await act(async () => {
    Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')!.set!.call(code, 'ABC123')
    code.dispatchEvent(new Event('input', { bubbles: true }))
  })
  await act(async () => document.querySelector<HTMLButtonElement>('.ant-modal-footer .ant-btn:not(.ant-btn-primary)')!.click())
  await act(async () => button('Giữ chỗ')!.click())
  await vi.waitFor(() => expect(radio('Không theo nhóm').classList.contains('ant-radio-wrapper-checked')).toBe(true))
  expect(document.querySelector('.ant-modal input[placeholder="Mã 6 ký tự"]')).toBeNull()
})

test('tải lỗi: báo không tải được và có Thử lại', async () => {
  vi.mocked(api).mockImplementation(async () => { throw new Error('500') })
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <App><MemoryRouter><RegistrationPage /></MemoryRouter></App>
    </QueryClientProvider>))
  await vi.waitFor(() => expect(document.body.textContent).toContain('Không tải được thông tin đăng ký.'))
  expect(button('Thử lại')).toBeDefined()
  expect(document.querySelector('h1')?.textContent).toBe('Đăng ký phòng')
})

test('chưa có kỳ mở: câu vì sao trống', async () => {
  vi.mocked(api).mockImplementation(async (path: string) => (path === '/me/registration' ? { ...REG, term: null } : []))
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient()}><App><MemoryRouter><RegistrationPage /></MemoryRouter></App></QueryClientProvider>))
  await vi.waitFor(() => expect(document.body.textContent).toContain('Hiện chưa có kỳ nào mở đăng ký ký túc xá.'))
})

test('đang giữ chỗ mà hóa đơn tải lỗi: báo lỗi và có Thử lại, không im lặng', async () => {
  const current = {
    id: 1, termId: 2, termName: 'Spring2027', type: 'NEW', roomTypeName: 'Phòng 4 người', price: 2500000, bedLabel: null,
    status: 'PENDING_PAYMENT', holdExpiresAt: '2026-11-04T01:00:00Z', group: null,
  } as unknown as Application
  vi.mocked(api).mockImplementation(async (path: string) => {
    if (path === '/me/invoices') throw new Error('500')
    return { ...REG, current }
  })
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <App><MemoryRouter><RegistrationPage /></MemoryRouter></App>
    </QueryClientProvider>))
  await vi.waitFor(() => expect(document.body.textContent).toContain('Không tải được hóa đơn.'))
  expect(button('Thử lại')).toBeDefined()
})

// Góp ý nhỏ của review lát 29.
const OPEN = { ...REG, phase: 'REGISTRATION', renewal: null, creditScore: 80 } as Registration

test('giữ chỗ thất bại: tải lại số suất', async () => {
  let remaining = 1
  vi.mocked(api).mockImplementation(async (path: string, init?: RequestInit) => {
    if (init?.method === 'POST') {
      remaining = 0
      throw new Error('hết suất')
    }
    return path === '/me/registration' ? { ...OPEN, roomTypes: [{ ...ROOM_TYPE, remaining }] } : []
  })
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient()}><App><MemoryRouter><RegistrationPage /></MemoryRouter></App></QueryClientProvider>))
  await vi.waitFor(() => expect(document.body.textContent).toContain('Còn 1 suất'))
  await act(async () => button('Giữ chỗ')!.click())
  await act(async () => document.querySelector<HTMLButtonElement>('.ant-modal-footer .ant-btn-primary')!.click())
  await vi.waitFor(() => expect(document.body.textContent).toContain('Hết suất'))
})

test('đợt đăng ký mở mà chưa có loại phòng: nói vì sao trống', async () => {
  await render(OPEN)
  expect(document.body.textContent).toContain('Kỳ này chưa mở loại phòng nào.')
})

test('ô mã nhóm có nhãn; hộp hỏi hủy đơn ghi rõ hai nút', async () => {
  const current = {
    id: 1, termId: 2, termName: 'Spring2027', type: 'NEW', roomTypeName: 'Phòng 4 người', price: 2500000, bedLabel: null,
    status: 'PENDING_PAYMENT', holdExpiresAt: '2026-11-04T01:00:00Z', group: null,
  } as unknown as Application
  await render({ ...OPEN, current })
  expect(document.querySelector('input[aria-label="Mã nhóm"]')).not.toBeNull()
  await act(async () => button('Hủy đơn')!.click())
  const labels = () => Array.from(document.querySelectorAll('.ant-popconfirm-buttons button')).map((b) => b.textContent)
  await vi.waitFor(() => expect(labels()).toEqual(['Giữ đơn', 'Hủy đơn']))
})

// Đợt 2: giá máy chủ trả đã tính từ ngày vào ở.
const ROUND2: Registration = {
  ...REG, phase: 'REGISTRATION', phaseClosesAt: '2027-01-20T10:00:00Z', renewal: null, creditScore: 100, moveInOn: '2027-01-25',
  roomTypes: [{ ...ROOM_TYPE, price: 1900000 }],
}

test('đợt 2: ghi ngày vào ở, giá là giá từ ngày vào ở', async () => {
  await render(ROUND2)
  expect(document.body.textContent).toContain('Đợt 2, vào ở từ 25/01/2027')
  expect(document.body.textContent).toContain('từ ngày vào ở')
  expect(document.body.textContent).not.toContain('cả kỳ')
})

test('đợt 2: đơn của đợt 2 ghi Giá từ ngày vào ở; đợt 1 vẫn Giá cả kỳ', async () => {
  const app = {
    id: 1, type: 'NEW', roomTypeName: 'Phòng 4 người', price: 1900000, bedLabel: null, status: 'PAID_WAITING_ALLOCATION',
    holdExpiresAt: '2027-01-15T03:00:00Z', group: null, moveInOn: '2027-01-25',
  } as unknown as Application
  await render({ ...ROUND2, current: app })
  expect(document.body.textContent).toContain('Giá từ ngày vào ở')
  expect(document.body.textContent).toContain('Đợt 2, vào ở từ 25/01/2027')
  expect(document.body.textContent).not.toContain('Giá cả kỳ')
  await act(async () => root.render(null))
  await render({ ...REG, current: { ...app, moveInOn: null } })
  expect(document.body.textContent).toContain('Giá cả kỳ')
  expect(document.body.textContent).not.toContain('Đợt 2')
})
