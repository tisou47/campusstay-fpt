// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api } from '../api/client'
import type { Invoice } from '../api/types'
import { InvoiceDetail } from './InvoiceDetail'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))

const OWED: Invoice = {
  id: 5, code: 'CS00000005', studentId: 1, studentCode: 'SE180001', fullName: 'An', termId: 1, termName: 'Spring2027', applicationId: 3,
  kind: 'REGISTRATION', amount: 3000000, paidAmount: 0, remaining: 3000000, status: 'UNPAID', dueAt: '2026-12-10T03:00:00Z', paidAt: null,
  createdAt: '2026-12-09T03:00:00Z', lines: [], transactions: [], simulateEnabled: false, note: null, utility: [],
  payment: { bankBin: '970422', accountNo: '0000000000', accountName: 'KTX', content: 'SEVQR CS00000005', amount: 3000000, qrUrl: 'x' },
  report: null, canReport: true,
}
const WAITING: Invoice['report'] = {
  status: 'WAITING', amount: 3000000, transferredOn: '2026-12-09', reference: 'FT1', rejectReason: null, createdAt: '2026-12-09T03:00:00Z', decidedAt: null,
}
const REJECTED: Invoice['report'] = { ...WAITING, status: 'REJECTED', rejectReason: 'Không thấy trên sao kê', decidedAt: '2026-12-09T05:00:00Z' }

let root: Root
beforeEach(() => {
  const media = { matches: false, addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {} }
  vi.stubGlobal('matchMedia', () => media)
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  vi.mocked(api).mockImplementation(async (path: string) =>
    path === '/clock' ? { now: '2026-12-09T03:00:00Z', zone: 'Asia/Ho_Chi_Minh', demo: false, offsetSeconds: 0 } : OWED)
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
})

const show = (invoice: Invoice, viewer: 'student' | 'staff' = 'student') => act(async () => root.render(
  <QueryClientProvider client={new QueryClient()}><App><InvoiceDetail invoice={invoice} viewer={viewer} /></App></QueryClientProvider>))
const text = () => document.body.textContent
const button = (label: string) => Array.from(document.querySelectorAll<HTMLButtonElement>('button')).find((b) => b.textContent === label)

test('báo đã chuyển: điền sẵn số còn thiếu và hôm nay, gửi đúng dữ liệu', async () => {
  await show(OWED)
  await act(async () => button('Tôi đã chuyển khoản')!.click())
  const amount = await vi.waitFor(() => {
    const el = document.querySelector<HTMLInputElement>('.ant-modal input#payment-report_amount')!
    expect(el.value).toBe('3.000.000')
    return el
  })
  expect(amount).toBeTruthy()
  await vi.waitFor(() => expect(document.querySelector<HTMLInputElement>('.ant-modal .ant-picker input')!.value).toBe('09/12/2026'))
  await act(async () => button('Gửi báo cáo')!.click())
  await vi.waitFor(() => {
    const post = vi.mocked(api).mock.calls.find(([p]) => p === '/me/invoices/5/payment-report')
    expect(JSON.parse(post![1]!.body as string)).toEqual({ amount: 3000000, transferredOn: '2026-12-09', reference: null })
  })
}, 15_000)

test('đang chờ: ghi khoản đã báo và hạn giữ suất, không còn nút', async () => {
  await show({ ...OWED, report: WAITING, canReport: false })
  expect(text()).toContain('Đang chờ quản lý KTX kiểm tra')
  expect(text()).toContain('09/12/2026')
  expect(text()).toContain('Suất phòng được giữ tới')
  expect(button('Tôi đã chuyển khoản')).toBeUndefined()
})

test('bị từ chối: hiện lý do; hết lượt báo thì mời tới văn phòng', async () => {
  await show({ ...OWED, report: REJECTED })
  expect(text()).toContain('Không thấy trên sao kê')
  expect(button('Tôi đã chuyển khoản')).toBeDefined()
  expect(text()).not.toContain('văn phòng')
  await show({ ...OWED, report: REJECTED, canReport: false })
  expect(text()).toContain('văn phòng')
  await show({ ...OWED, report: REJECTED })
  expect(text()).not.toContain('văn phòng')
  await show({ ...OWED, status: 'CANCELLED', payment: null, report: REJECTED, canReport: false })
  expect(text()).toContain('văn phòng')
})

test('hóa đơn vừa hết hạn giữ chỗ vẫn báo được; đã trả đủ hoặc cán bộ xem thì không hiện gì', async () => {
  await show({ ...OWED, status: 'CANCELLED', payment: null })
  expect(button('Tôi đã chuyển khoản')).toBeDefined()
  await show({ ...OWED, status: 'PAID', payment: null, remaining: 0, report: REJECTED, canReport: false })
  expect(text()).not.toContain('sao kê')
  await show(OWED, 'staff')
  expect(button('Tôi đã chuyển khoản')).toBeUndefined()
})
