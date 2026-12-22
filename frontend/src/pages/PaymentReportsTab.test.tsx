// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api } from '../api/client'
import type { PaymentReportRow, PaymentTransaction } from '../api/types'
import { useAuth } from '../auth/AuthContext'
import { PaymentsPage } from './PaymentsPage'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))
vi.mock('../auth/AuthContext', () => ({ useAuth: vi.fn() }))

const TX: PaymentTransaction = {
  id: 90, gateway: 'SEPAY', gatewayTxId: '1', amount: 3000000, content: 'chuyen tien phong', receivedAt: '2026-12-09T02:00:00Z', invoiceId: null,
  invoiceCode: null, studentCode: null, fullName: null, result: 'UNMATCHED', note: null, refundDue: 0, refundedAmount: 0, refundedAt: null,
  refundNote: null, matchedAt: null, createdAt: '2026-12-09T02:00:00Z',
}
const WAITING: PaymentReportRow = {
  id: 7, invoiceId: 5, invoiceCode: 'CS00000005', studentCode: 'SE180001', fullName: 'Trần An', remaining: 3000000, amount: 3000000,
  transferredOn: '2026-12-09', reference: 'FT55', status: 'WAITING', holdExpiresAt: '2026-12-10T03:00:00Z', rejectReason: null,
  createdAt: '2026-12-09T03:00:00Z', decidedAt: null, suggestions: [{ ...TX, note: 'Kế toán đã ghi tay giao dịch mã FT1' }],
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

const open = async (role: string) => {
  vi.mocked(api).mockReset()
  vi.mocked(useAuth).mockReturnValue({ user: { roles: [role] } } as unknown as ReturnType<typeof useAuth>)
  vi.mocked(api).mockImplementation(async (path: string, init?: RequestInit) => {
    if (init?.method === 'POST') return { ...TX, result: 'MATCHED', invoiceCode: 'CS00000005' }
    if (path === '/clock') return { now: '2026-12-09T05:00:00Z', zone: 'Asia/Ho_Chi_Minh', demo: false, offsetSeconds: 0 }
    if (path === '/admin/payment-reports?status=WAITING') return [WAITING]
    if (path === '/admin/payment-reports?status=DECIDED') return [{ ...WAITING, id: 8, status: 'REJECTED', rejectReason: 'Không có trên sao kê', suggestions: [] }]
    return []
  })
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter initialEntries={['/payments?tab=reports']}><App><PaymentsPage /></App></MemoryRouter>
    </QueryClientProvider>))
  await vi.waitFor(() => expect(row(7)).toBeTruthy())
}
const row = (id: number) => document.querySelector<HTMLElement>(`tr[data-row-key='${id}']`)
const button = (label: string, scope: ParentNode = document) =>
  Array.from(scope.querySelectorAll<HTMLButtonElement>('button')).find((b) => b.textContent?.replace(/\s/g, '') === label.replace(/\s/g, ''))
const modal = () => document.querySelector<HTMLElement>('.ant-modal-wrap:not([style*="display: none"]) .ant-modal')!
const posts = (path: string) => vi.mocked(api).mock.calls.filter(([p, i]) => p === path && i?.method === 'POST').map(([, i]) => JSON.parse(i!.body as string))
const type = async (el: HTMLInputElement | HTMLTextAreaElement, value: string) => act(async () => {
  Object.getOwnPropertyDescriptor(Object.getPrototypeOf(el), 'value')!.set!.call(el, value)
  el.dispatchEvent(new Event('input', { bubbles: true }))
})

test('kế toán ghép giao dịch được gợi ý', async () => {
  await open('ACCOUNTANT')
  expect(row(7)!.textContent).toContain('chuyen tien phong')
  expect(row(7)!.textContent).toContain('Kế toán đã ghi tay giao dịch mã FT1')
  expect(row(8)!.textContent).toContain('Không có trên sao kê')
  await act(async () => button('Ghép', row(7)!)!.click())
  await act(async () => (await vi.waitFor(() => {
    const ok = button('Ghép', document.querySelector('.ant-popover, .ant-popconfirm') ?? document.createElement('div'))
    expect(ok).toBeTruthy()
    return ok!
  })).click())
  expect(document.querySelector('.ant-popover')!.textContent).toContain('Kế toán đã ghi tay giao dịch mã FT1')
  await vi.waitFor(() => expect(posts('/admin/payments/transactions/90/match')).toEqual([{ invoiceId: 5 }]))
}, 15_000)

test('kế toán ghi giao dịch: điền sẵn theo báo cáo, sửa được mã', async () => {
  await open('ACCOUNTANT')
  await act(async () => button('Ghi giao dịch', row(7)!)!.click())
  const code = await vi.waitFor(() => {
    const el = modal().querySelector<HTMLInputElement>('input#payment-record_reference')!
    expect(el.value).toBe('FT55')
    return el
  })
  await type(code, 'FT56')
  await act(async () => button('Ghi giao dịch', modal())!.click())
  await vi.waitFor(() => expect(posts('/admin/payment-reports/7/record')).toEqual([{ reference: 'FT56', amount: 3000000, receivedOn: '2026-12-09' }]))
}, 15_000)

test('quản lý từ chối kèm lý do, không ghi giao dịch được; nhân viên chỉ xem', async () => {
  await open('DORM_MANAGER')
  expect(button('Ghi giao dịch', row(7)!)).toBeUndefined()
  await act(async () => button('Từ chối', row(7)!)!.click())
  await type(await vi.waitFor(() => modal().querySelector('textarea')!), 'Không thấy khoản này trên sao kê')
  await act(async () => button('Từ chối', modal())!.click())
  await vi.waitFor(() => expect(posts('/admin/payment-reports/7/reject')).toEqual([{ reason: 'Không thấy khoản này trên sao kê' }]))
  await open('DORM_STAFF')
  expect(button('Từ chối', row(7)!)).toBeUndefined()
  expect(button('Ghép', row(7)!)).toBeUndefined()
}, 15_000)
