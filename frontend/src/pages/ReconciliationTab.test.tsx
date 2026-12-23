// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import dayjs from 'dayjs'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api, ApiErrorResponse } from '../api/client'
import type { PaymentTransaction, ReconciliationItem, ReconciliationRun } from '../api/types'
import { useAuth } from '../auth/AuthContext'
import { PaymentsPage } from './PaymentsPage'
import { dayDisabled } from './ReconciliationTab'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))
vi.mock('../auth/AuthContext', () => ({ useAuth: vi.fn() }))

const RUN: ReconciliationRun = {
  id: 12, fromDay: '2026-11-01', toDay: '2026-11-30', fileName: 'sao-ke-thang-11.xlsx', firstDay: '2026-11-02', lastDay: '2026-11-20',
  matched: 42, ownMatched: 2, outgoing: 5, outside: 3, missing: 2, notInBank: 1, amountDiffers: 1, open: 3, createdBy: 'ketoan@campusstay.test',
  createdAt: '2026-12-01T02:00:00Z',
}
const OLDER: ReconciliationRun = {
  ...RUN, id: 11, fromDay: '2026-10-01', toDay: '2026-10-31', fileName: 'sao-ke-thang-10.csv', firstDay: '2026-10-01', lastDay: '2026-10-31',
  matched: 30, ownMatched: 0, outgoing: 0, outside: 0, missing: 0, notInBank: 0, amountDiffers: 0, open: 0,
}
const TX: PaymentTransaction = {
  id: 90, gateway: 'MANUAL', gatewayTxId: 'ABC123', amount: 1200000, content: 'CS00000119 SE180001', receivedAt: '2026-11-13T02:00:00Z',
  invoiceId: 119, invoiceCode: 'CS00000119', studentCode: 'SE180001', fullName: 'Trần An', result: 'MATCHED', note: null, refundDue: 0,
  refundedAmount: 0, refundedAt: null, refundNote: null, matchedAt: '2026-11-13T02:00:00Z', createdAt: '2026-11-13T02:00:00Z',
}
const item = (id: number, patch: Partial<ReconciliationItem>): ReconciliationItem => ({
  id, kind: 'MISSING', status: 'OPEN', day: '2026-11-12', bankDay: '2026-11-12', bankReference: 'FT2631', bankAmount: 2500000,
  bankContent: 'CS00000123 tien phong', transaction: null, recordedBy: null, own: false, suggestedInvoiceId: 123,
  suggestedInvoiceCode: 'CS00000123', note: null, decidedBy: null, decidedAt: null, ...patch,
})
const ITEMS = [
  item(101, {}),
  item(102, { bankReference: null, suggestedInvoiceId: null, suggestedInvoiceCode: null, bankContent: 'chuyen khoan' }),
  item(103, { kind: 'NOT_IN_BANK', day: '2026-11-13', bankDay: null, bankReference: null, bankAmount: null, bankContent: null, transaction: TX,
    recordedBy: 'ketoan@campusstay.test', own: true, suggestedInvoiceId: null, suggestedInvoiceCode: null }),
  item(104, { kind: 'AMOUNT_DIFFERS', status: 'CLOSED', bankAmount: 1190000, transaction: { ...TX, gateway: 'SEPAY' }, note: 'Ngân hàng trừ phí chuyển khoản',
    decidedBy: 'quanly@campusstay.test', decidedAt: '2026-12-01T03:00:00Z', suggestedInvoiceId: null, suggestedInvoiceCode: null }),
  item(105, { status: 'RECORDED', transaction: { ...TX, id: 91, gatewayTxId: 'FT2650' }, suggestedInvoiceId: null, suggestedInvoiceCode: null }),
  item(106, { kind: 'NOT_IN_BANK', status: 'REPLACED', transaction: TX, suggestedInvoiceId: null, suggestedInvoiceCode: null }),
]

let root: Root
let client: QueryClient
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

const open = async (role: string, upload?: () => unknown) => {
  vi.mocked(api).mockReset()
  vi.mocked(useAuth).mockReturnValue({ user: { roles: [role] } } as unknown as ReturnType<typeof useAuth>)
  vi.mocked(api).mockImplementation(async (path: string, init?: RequestInit) => {
    if (path === '/clock') return { now: '2026-12-09T05:00:00Z', zone: 'Asia/Ho_Chi_Minh', demo: false, offsetSeconds: 0 }
    if (path === '/admin/reconciliations' && init?.method === 'POST') return upload ? upload() : { run: { ...RUN, id: 13 }, items: [] }
    if (path === '/admin/reconciliations') return [RUN, OLDER]
    if (path === '/admin/reconciliations/12') return { run: RUN, items: ITEMS }
    if (path === '/admin/reconciliations/11') return { run: OLDER, items: [] }
    if (path === '/admin/reconciliations/13') return { run: { ...RUN, id: 13 }, items: [] }
    if (path.endsWith('/record')) return { ...ITEMS[0], status: 'RECORDED', transaction: { ...TX, invoiceCode: 'CS00000123', result: 'MATCHED' } }
    if (path.endsWith('/close')) return { ...ITEMS[0], status: 'CLOSED' }
    if (path.startsWith('/admin/invoices')) return { items: [], total: 0, page: 0, size: 20 }
    return []
  })
  client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  await act(async () => root.render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={['/payments?tab=reconciliation']}><App><PaymentsPage /></App></MemoryRouter>
    </QueryClientProvider>))
}
// The first render of the whole Payments page can be slow on a busy machine.
const opened = async () => vi.waitFor(() => expect(row(101)).toBeTruthy(), { timeout: 4000 })
const row = (id: number) => document.querySelector<HTMLElement>(`tr[data-row-key='${id}']`)
const button = (label: string, scope: ParentNode = document) =>
  Array.from(scope.querySelectorAll<HTMLButtonElement>('button')).find((b) => b.textContent?.replace(/\s/g, '') === label.replace(/\s/g, ''))
const modal = () => document.querySelector<HTMLElement>('.ant-modal-wrap:not([style*="display: none"]) .ant-modal')!
const posts = (suffix: string) => vi.mocked(api).mock.calls.filter(([p, i]) => p.endsWith(suffix) && i?.method === 'POST')
const type = async (el: HTMLTextAreaElement, text: string) => {
  await act(async () => {
    Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype, 'value')!.set!.call(el, text)
    el.dispatchEvent(new Event('input', { bubbles: true }))
  })
}

test('mở lần mới nhất: số từng nhóm, dòng bỏ qua, và cảnh báo khi tệp không phủ hết khoảng ngày', async () => {
  await open('ACCOUNTANT')
  await opened()
  const text = document.body.textContent!
  expect(text).toContain('Khớp 42')
  expect(text).toContain('Thiếu trong hệ thống 2')
  expect(text).toContain('Không có ở ngân hàng 1')
  expect(text).toContain('Lệch tiền 1')
  expect(text).toContain('5 dòng tiền ra')
  expect(text).toContain('3 dòng ngoài khoảng ngày')
  const warning = document.querySelector('.ant-alert-warning')!.textContent!
  expect(warning).toContain('02/11/2026')
  expect(warning).toContain('20/11/2026')
  expect(warning).toContain('có thể')
  // The one who compared had typed in two of the matched transfers.
  expect(text).toContain('2 khoản khớp do chính ketoan@campusstay.test ghi tay')

  expect(row(101)!.textContent).toContain('FT2631')
  expect(row(101)!.textContent).toContain('2.500.000')
  expect(row(101)!.textContent).toContain('CS00000123')
  expect(row(103)!.textContent).toContain('ABC123')
  expect(row(103)!.textContent).toContain('SE180001')
  expect(row(103)!.textContent).toContain('ketoan@campusstay.test')
  expect(row(104)!.textContent).toContain('Đã đóng')
  expect(row(104)!.textContent).toContain('Ngân hàng trừ phí chuyển khoản')
  expect(row(104)!.textContent).toContain('quanly@campusstay.test')
  expect(row(105)!.textContent).toContain('Đã ghi vào hóa đơn')
  expect(row(106)!.textContent).toContain('Đã thay bằng lần sau')
  // The older run covers its whole range: no warning when it is opened.
  await act(async () => row(11)!.click())
  await vi.waitFor(() => expect(api).toHaveBeenCalledWith('/admin/reconciliations/11'))
  await vi.waitFor(() => expect(document.body.textContent).toContain('Khớp 30'))
  expect(document.querySelector('.ant-alert-warning')).toBeNull()
})

test('ghi vào hóa đơn: chỉ dòng thiếu còn mở có mã giao dịch, điền sẵn hóa đơn gợi ý, rồi làm mới thanh toán và tổng quan', async () => {
  await open('ACCOUNTANT')
  await opened()
  expect(button('Ghi vào hóa đơn', row(101)!)).toBeTruthy()
  expect(button('Ghi vào hóa đơn', row(102)!)).toBeUndefined()
  expect(button('Ghi vào hóa đơn', row(103)!)).toBeUndefined()
  expect(button('Ghi vào hóa đơn', row(105)!)).toBeUndefined()
  const invalidate = vi.spyOn(client, 'invalidateQueries')

  await act(async () => button('Ghi vào hóa đơn', row(101)!)!.click())
  await vi.waitFor(() => expect(modal().textContent).toContain('CS00000123'))
  await act(async () => button('Ghi', modal())!.click())
  await vi.waitFor(() => expect(posts('/admin/reconciliations/items/101/record')).toHaveLength(1))
  expect(JSON.parse(posts('/admin/reconciliations/items/101/record')[0][1]!.body as string)).toEqual({ invoiceId: 123 })
  await vi.waitFor(() => expect(invalidate).toHaveBeenCalledWith({ queryKey: ['dashboard'] }))
  expect(invalidate).toHaveBeenCalledWith({ queryKey: ['payments'] })
})

test('quản lý không ghi bù được; người đã ghi tay không tự đóng chỗ lệch của mình', async () => {
  await open('DORM_MANAGER')
  await opened()
  expect(button('Ghi vào hóa đơn')).toBeUndefined()
  expect(button('Đóng', row(101)!)!.disabled).toBe(false)
  expect(button('Đóng', row(103)!)!.disabled).toBe(true)
  expect(row(103)!.textContent).toContain('người khác')
  expect(button('Đóng', row(104)!)).toBeUndefined()
})

test('đóng chỗ lệch cần ghi chú 10–500 ký tự', async () => {
  await open('DORM_MANAGER')
  await opened()
  await act(async () => button('Đóng', row(101)!)!.click())
  const note = await vi.waitFor(() => modal().querySelector('textarea')!)
  await type(note, 'ngắn quá')
  await act(async () => button('Đóng chỗ lệch', modal())!.click())
  await vi.waitFor(() => expect(modal().textContent).toContain('10'))
  expect(posts('/close')).toHaveLength(0)

  await type(note, '  Khoản tiền không phải tiền KTX  ')
  await act(async () => button('Đóng chỗ lệch', modal())!.click())
  await vi.waitFor(() => expect(posts('/admin/reconciliations/items/101/close')).toHaveLength(1))
  expect(JSON.parse(posts('/admin/reconciliations/items/101/close')[0][1]!.body as string)).toEqual({ note: 'Khoản tiền không phải tiền KTX' })
})

const pick = async (name: string) => {
  const input = document.querySelector<HTMLInputElement>('input[type=file]')!
  const file = new File(['a'], name)
  Object.defineProperty(input, 'files', { value: [file], configurable: true })
  await act(async () => input.dispatchEvent(new Event('change', { bubbles: true })))
  return file
}

test('tải lên: gửi tệp và khoảng ngày, mở lần mới; lỗi 422 hiện nguyên câu của máy chủ', async () => {
  await open('ACCOUNTANT', () => {
    throw new ApiErrorResponse(422, 'INVALID_FILE', 'Thiếu cột "Số tiền ghi có"', null)
  })
  await opened()
  expect(button('Đối soát')!.disabled).toBe(true)
  const file = await pick('sao-ke.xlsx')
  await vi.waitFor(() => expect(document.body.textContent).toContain('sao-ke.xlsx'))
  await act(async () => button('Đối soát')!.click())
  await vi.waitFor(() => expect(document.querySelector('.ant-alert-error')?.textContent).toContain('Thiếu cột "Số tiền ghi có"'))
  const body = posts('/admin/reconciliations')[0][1]!.body as FormData
  expect(body.get('file')).toBe(file)
  expect(body.get('from')).toBe('2026-12-01')
  expect(body.get('to')).toBe('2026-12-09')
})

test('tải lên thành công thì mở lần vừa đối soát', async () => {
  await open('ACCOUNTANT')
  await opened()
  await pick('sao-ke.csv')
  await act(async () => button('Đối soát')!.click())
  await vi.waitFor(() => expect(posts('/admin/reconciliations')).toHaveLength(1))
  await vi.waitFor(() => expect(row(101)).toBeNull())
})

test('ngày chọn được: không sau hôm nay, khoảng tối đa 366 ngày', () => {
  const today = dayjs('2026-12-09')
  expect(dayDisabled(dayjs('2026-12-10'), null, today)).toBe(true)
  expect(dayDisabled(dayjs('2026-12-09'), null, today)).toBe(false)
  expect(dayDisabled(dayjs('2025-12-08'), dayjs('2026-12-09'), today)).toBe(true)
  expect(dayDisabled(dayjs('2025-12-09'), dayjs('2026-12-09'), today)).toBe(false)
  expect(dayDisabled(dayjs('2026-12-09'), dayjs('2025-12-09'), today)).toBe(false)
  expect(dayDisabled(dayjs('2026-12-09'), dayjs('2025-12-08'), today)).toBe(true)
})

test('thẻ Đối soát chỉ có cho kế toán và quản lý', async () => {
  await open('DORM_STAFF')
  await vi.waitFor(() => expect(document.querySelector('.ant-tabs')).toBeTruthy())
  expect(document.querySelector('.ant-tabs')!.textContent).not.toContain('Đối soát')
  expect(vi.mocked(api).mock.calls.some(([p]) => p.startsWith('/admin/reconciliations'))).toBe(false)
})
