// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act, type ReactNode } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api } from '../../api/client'
import { formatVnd } from '../../lib/format'
import { fmtDateTime } from './format'
import { InvoicesPage } from './InvoicesPage'
import { MyRoomPage } from './MyRoomPage'
import { StudentProfilePage } from './StudentProfilePage'
import { SurveyPage } from './SurveyPage'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))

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

async function render(page: ReactNode, data: Record<string, unknown>) {
  vi.mocked(api).mockImplementation(async (path: string) => {
    if (!(path in data)) throw new Error('500')
    return data[path]
  })
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <App><MemoryRouter>{page}</MemoryRouter></App>
    </QueryClientProvider>))
}
const text = () => document.body.textContent ?? ''
const retry = () => Array.from(document.querySelectorAll('button')).some((b) => b.textContent?.replace(/\s/g, '') === 'Thửlại')

const INVOICE = {
  id: 1, code: 'HD0001', termName: 'Spring2027', kind: 'ROOM', amount: 2500000, paidAmount: 0, remaining: 2500000,
  status: 'UNPAID', dueAt: '2026-11-06T03:00:00Z', paidAt: null, createdAt: '2026-11-06T01:00:00Z',
  lines: [], payment: null, transactions: [], simulateEnabled: false, note: null, utility: [], report: null, canReport: false,
}

test('hóa đơn: số tiền còn phải trả và hạn trả ở dòng đầu', async () => {
  await render(<InvoicesPage />, { '/me/invoices': [INVOICE] })
  await vi.waitFor(() => expect(document.querySelector('.cs-amount')?.textContent).toBe(formatVnd(2500000)))
  expect(text()).toContain(`Hạn ${fmtDateTime('2026-11-06T03:00:00Z')}`)
})

test('hóa đơn: tải lỗi thì Thử lại', async () => {
  await render(<InvoicesPage />, {})
  await vi.waitFor(() => expect(text()).toContain('Không tải được hóa đơn'))
  expect(retry()).toBe(true)
})

test('hóa đơn: trống thì nói vì sao', async () => {
  await render(<InvoicesPage />, { '/me/invoices': [] })
  await vi.waitFor(() => expect(text()).toContain('Bạn chưa có hóa đơn nào.'))
})

const ROOM = { termId: null, termName: null, status: 'NONE', roommates: [], history: [] }

test('phòng: chưa có phòng thì nói vì sao', async () => {
  await render(<MyRoomPage />, { '/me/room': ROOM, '/me/inspections': [], '/me/refunds': [] })
  await vi.waitFor(() => expect(text()).toContain('Bạn chưa có phòng trong kỳ nào'))
})

test('phòng: tải lỗi thì Thử lại', async () => {
  await render(<MyRoomPage />, { '/me/inspections': [], '/me/refunds': [] })
  await vi.waitFor(() => expect(text()).toContain('Không tải được thông tin phòng'))
  expect(retry()).toBe(true)
})

test('phòng: biên bản tải lỗi thì báo lỗi riêng phần biên bản', async () => {
  await render(<MyRoomPage />, { '/me/room': ROOM, '/me/refunds': [] })
  await vi.waitFor(() => expect(text()).toContain('Không tải được biên bản'))
  expect(text()).toContain('Bạn chưa có phòng trong kỳ nào')
})

test('phòng: khoản hoàn tải lỗi thì báo lỗi riêng phần đó', async () => {
  await render(<MyRoomPage />, { '/me/room': ROOM, '/me/inspections': [] })
  await vi.waitFor(() => expect(text()).toContain('Không tải được khoản được hoàn'))
})

test('hồ sơ: tải lỗi thì Thử lại', async () => {
  await render(<StudentProfilePage />, {})
  await vi.waitFor(() => expect(text()).toContain('Không tải được hồ sơ'))
  expect(retry()).toBe(true)
})

test('khảo sát: tải lỗi thì Thử lại, không có nút Lưu', async () => {
  await render(<SurveyPage />, {})
  await vi.waitFor(() => expect(text()).toContain('Không tải được khảo sát'))
  expect(retry()).toBe(true)
  expect(text()).not.toContain('Lưu câu trả lời')
})

test('khảo sát: chưa có câu hỏi thì nói vì sao', async () => {
  await render(<SurveyPage />, { '/me/survey': { questions: [], answers: null, updatedAt: null, missing: [] } })
  await vi.waitFor(() => expect(text()).toContain('Ban quản lý chưa đặt câu hỏi khảo sát nào.'))
  expect(text()).not.toContain('Lưu câu trả lời')
})

// Góp ý nhỏ của review lát 29.
const CLOCK = { zone: 'Asia/Ho_Chi_Minh', demo: true, offsetSeconds: 0 }

test('hóa đơn: quá hạn theo giờ nghiệp vụ thì ghi "Quá hạn"; chưa tới hạn thì không', async () => {
  await render(<InvoicesPage />, { '/me/invoices': [INVOICE], '/clock': { ...CLOCK, now: '2026-11-06T04:00:00Z' } })
  await vi.waitFor(() => expect(text()).toContain(`Quá hạn ${fmtDateTime('2026-11-06T03:00:00Z')}`))
  act(() => root.unmount())
  root = createRoot(document.body.appendChild(document.createElement('div')))
  await render(<InvoicesPage />, { '/me/invoices': [INVOICE], '/clock': { ...CLOCK, now: '2026-11-06T02:00:00Z' } })
  await vi.waitFor(() => expect(text()).toContain('Hạn '))
  expect(text()).not.toContain('Quá hạn')
})

test('hóa đơn: còn nợ thì nhãn mở rộng nói có cách trả', async () => {
  const payment = { qrUrl: '', amount: 1, accountNo: '1', accountName: 'KTX', content: 'HD0001' }
  await render(<InvoicesPage />, { '/me/invoices': [{ ...INVOICE, payment }, { ...INVOICE, id: 2, status: 'PAID' }] })
  await vi.waitFor(() => expect(Array.from(document.querySelectorAll('.ant-collapse-header')).map((h) => h.textContent))
    .toEqual(['Xem chi tiết và cách trả', 'Xem chi tiết']))
})

test('hóa đơn điện nước trên điện thoại: danh sách, không phải bảng rộng', async () => {
  const utility = [{
    room: 'DOM_A-101', elecUsed: 210, elecQuota: 200, elecExcess: 10, elecPrice: 3000, waterUsed: 8, waterQuota: 10, waterExcess: 0,
    waterPrice: 15000, roomTotal: 30000, nights: 30, roomNights: 120, amount: 7500,
  }]
  await render(<InvoicesPage />, { '/me/invoices': [{ ...INVOICE, utility }] })
  await vi.waitFor(() => expect(document.querySelector('.ant-collapse-header')).not.toBeNull())
  await act(async () => document.querySelector<HTMLElement>('.ant-collapse-header')!.click())
  expect(text()).toContain('Phần của bạn')
  expect(text()).toContain(formatVnd(7500))
  expect(Array.from(document.querySelectorAll('th')).map((t) => t.textContent)).not.toContain('Cả phòng')
})

test('khảo sát: lưu xong thì việc tiếp theo ở trang chủ được tải lại', async () => {
  const survey = { questions: [{ code: 'q1', text: 'Ngủ sớm', lowLabel: 'ít', highLabel: 'nhiều' }], answers: { q1: 3 }, updatedAt: null, missing: [] }
  vi.mocked(api).mockImplementation(async () => survey)
  const client = new QueryClient()
  client.setQueryData(['me', 'registration'], { surveyDone: false })
  await act(async () => root.render(<QueryClientProvider client={client}><App><MemoryRouter><SurveyPage /></MemoryRouter></App></QueryClientProvider>))
  await vi.waitFor(() => expect(text()).toContain('Lưu câu trả lời'))
  await act(async () => document.querySelector<HTMLButtonElement>('button[type="submit"]')!.click())
  await vi.waitFor(() => expect(client.getQueryState(['me', 'registration'])?.isInvalidated).toBe(true))
})

const ORDER = { reason: 'DISCIPLINE', note: 'x'.repeat(500), leaveBy: '2026-11-10', overdue: false }
const roomWith = (status: string, termination: object | null) => render(<MyRoomPage />, {
  '/me/room': ROOM, '/me/inspections': [], '/me/refunds': [], '/me/stays': [{ status, checkInAllowed: false, termination }],
})

test('phòng: có quyết định thì hiện hạn, lý do, ghi chú và cách trả phòng', async () => {
  await roomWith('CHECKED_IN', ORDER)
  await vi.waitFor(() => expect(text()).toContain('Bạn phải rời ký túc xá trước hết ngày 10/11/2026'))
  expect(text()).toContain('Lý do: Kỷ luật')
  expect(text()).toContain('Trả phòng trên app hoặc tại quầy KTX')
  const note = [...document.querySelectorAll<HTMLElement>('.ant-alert *')].find((e) => e.childElementCount === 0 && e.textContent === ORDER.note)
  expect(note?.style.overflowWrap).toBe('anywhere')
  expect(document.querySelector('.ant-alert-warning')).not.toBeNull()
})

test('phòng: quá hạn rời thì cảnh báo màu lỗi; đã trả phòng thì thôi', async () => {
  await roomWith('CHECKED_IN', { ...ORDER, overdue: true })
  await vi.waitFor(() => expect(document.querySelector('.ant-alert-error')?.textContent).toContain('Bạn đã quá hạn rời ký túc xá'))
  await act(async () => root.render(null))
  await roomWith('CHECKOUT_PENDING', ORDER)
  await vi.waitFor(() => expect(text()).toContain('Bạn chưa có phòng trong kỳ nào'))
  expect(text()).not.toContain('Bạn phải rời ký túc xá')
})

test('phòng: không tải được quyết định thì báo lỗi, không im lặng', async () => {
  await render(<MyRoomPage />, { '/me/room': ROOM, '/me/inspections': [], '/me/refunds': [] })
  await vi.waitFor(() => expect(text()).toContain('Không kiểm tra được quyết định rời ký túc xá'))
})

// Nhận phòng muộn.
const assigned = (lateCheckIn: object | null, more: object = {}) => render(<MyRoomPage />, {
  '/me/room': ROOM, '/me/inspections': [], '/me/refunds': [],
  '/me/stays': [{
    bookingId: 42, status: 'ASSIGNED', checkInAllowed: false, termination: null, moveInOn: '2027-01-04', checkInDeadline: '2027-01-18',
    lateCheckIn: { canRequest: false, earliest: null, latest: null, status: null, requestedOn: null, approvedOn: null, decisionNote: null, ...lateCheckIn },
    ...more,
  }],
})
const button = (t: string) => Array.from(document.querySelectorAll<HTMLButtonElement>('button')).find((b) => b.textContent?.replace(/\s/g, '') === t.replace(/\s/g, ''))

test('phòng: chưa nhận phòng thì ghi hạn; xin muộn được thì có nút mở form, nói rõ mỗi kỳ một lần', async () => {
  await assigned({ canRequest: true, earliest: '2027-01-19', latest: '2027-02-01' })
  await vi.waitFor(() => expect(text()).toContain('Hạn nhận phòng: 18/01/2027'))
  await act(async () => button('Xin nhận phòng muộn')!.click())
  const shown = () => document.querySelector('.ant-modal-wrap:not([style*="display: none"]) .ant-modal')?.textContent ?? ''
  await vi.waitFor(() => expect(shown()).toContain('Mỗi kỳ chỉ xin được một lần'))
  expect(shown()).toContain('Từ 19/01/2027 đến 01/02/2027')
})

test('phòng: hai kỳ cùng chưa nhận thì mỗi kỳ một hạn', async () => {
  const stay = { status: 'ASSIGNED', checkInAllowed: false, termination: null, lateCheckIn: null }
  await render(<MyRoomPage />, {
    '/me/room': ROOM, '/me/inspections': [], '/me/refunds': [],
    '/me/stays': [
      { ...stay, bookingId: 2, termName: 'Spring2027', checkInDeadline: '2027-01-18' },
      { ...stay, bookingId: 1, termName: 'Fall2026', checkInDeadline: '2026-11-20' },
    ],
  })
  await vi.waitFor(() => expect(text()).toContain('Nhận phòng kỳ Fall2026Hạn nhận phòng: 20/11/2026'))
  expect(text()).toContain('Nhận phòng kỳ Spring2027Hạn nhận phòng: 18/01/2027')
})

test('phòng: không xin được thì không có nút', async () => {
  await assigned({})
  await vi.waitFor(() => expect(text()).toContain('Hạn nhận phòng: 18/01/2027'))
  expect(button('Xin nhận phòng muộn')).toBeUndefined()
})

test('phòng: đơn chờ duyệt, đã duyệt, bị từ chối', async () => {
  await assigned({ status: 'PENDING', requestedOn: '2027-01-25' })
  await vi.waitFor(() => expect(text()).toContain('Đang chờ duyệt, xin đến ngày 25/01/2027'))
  await act(async () => root.render(null))
  await assigned({ status: 'APPROVED', requestedOn: '2027-01-25', approvedOn: '2027-01-22' }, { checkInDeadline: '2027-01-22' })
  await vi.waitFor(() => expect(text()).toContain('Được nhận phòng muộn tới hết ngày 22/01/2027'))
  await act(async () => root.render(null))
  await assigned({ status: 'REJECTED', requestedOn: '2027-01-25', decisionNote: 'Không có giấy xác nhận thực tập' })
  await vi.waitFor(() => expect(text()).toContain('Không có giấy xác nhận thực tập'))
  expect(text()).toContain('Hạn nhận phòng: 18/01/2027')
})
