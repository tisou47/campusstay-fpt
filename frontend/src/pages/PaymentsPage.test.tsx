// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api } from '../api/client'
import type { RefundQueueItem } from '../api/types'
import { useAuth } from '../auth/AuthContext'
import { PaymentsPage } from './PaymentsPage'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))
vi.mock('../auth/AuthContext', () => ({ useAuth: vi.fn() }))

const line = (id: number, exported: boolean): RefundQueueItem => ({
  source: 'REFUND', id, studentCode: `SE18000${id}`, fullName: 'An', kind: 'ROOM_FEE', amount: 300000, reason: 'Hoàn tiền phòng',
  createdAt: '2026-12-09T03:00:00Z', bankBin: '970436', accountNo: '0123456789', holderName: 'NGUYEN VAN A',
  missingAccount: false, exported, refundDue: 300000, refundedAmount: 0,
})

let root: Root
beforeEach(() => {
  const media = { matches: false, addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {} }
  vi.stubGlobal('matchMedia', () => media)
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  vi.mocked(useAuth).mockReturnValue({ user: { roles: ['DORM_MANAGER'] } } as unknown as ReturnType<typeof useAuth>)
  vi.mocked(api).mockImplementation(async (path: string) => {
    if (path === '/admin/refund-queue') return [line(1, true), line(2, false)]
    if (path === '/clock') return { now: '2026-12-09T03:00:00Z', zone: 'Asia/Ho_Chi_Minh', demo: false, offsetSeconds: 0 }
    return []
  })
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
})

const buttons = (text: string) =>
  Array.from(document.querySelectorAll<HTMLButtonElement>('button')).filter((b) => b.textContent?.replace(/\s/g, '') === text.replace(/\s/g, ''))

test('chỉ dòng đã xuất file có nút Ngân hàng trả lại; lý do ngắn bị chặn', async () => {
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient()}><MemoryRouter><App><PaymentsPage /></App></MemoryRouter></QueryClientProvider>))
  await act(async () => (Array.from(document.querySelectorAll('.ant-tabs-tab')).find((t) => t.textContent === 'Cần hoàn') as HTMLElement).click())
  await vi.waitFor(() => expect(buttons('Đã hoàn')).toHaveLength(2))
  expect(buttons('Ngân hàng trả lại')).toHaveLength(1)

  await act(async () => buttons('Ngân hàng trả lại')[0].click())
  const textarea = await vi.waitFor(() => document.querySelector<HTMLTextAreaElement>('.ant-modal textarea')!)
  const setValue = Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype, 'value')!.set!
  await act(async () => {
    setValue.call(textarea, 'sai')
    textarea.dispatchEvent(new Event('input', { bubbles: true }))
  })
  await act(async () => buttons('Ghi nhận')[0].click())
  await vi.waitFor(() => expect(document.querySelector('.ant-modal')!.textContent).toContain('Lý do cần ít nhất 10 ký tự'))
  expect(vi.mocked(api).mock.calls.some(([p]) => String(p).includes('/bounce'))).toBe(false)
}, 15_000) // opens a modal and types: past 5 s when the whole suite runs in parallel

test('hàng chờ hoàn ghi còn phải hoàn và số đã hoàn (dòng 64)', async () => {
  const partly: RefundQueueItem = { ...line(2, false), source: 'TRANSACTION', amount: 50000, refundDue: 150000, refundedAmount: 100000 }
  vi.mocked(api).mockImplementation(async (path: string) => {
    if (path === '/admin/refund-queue') return [line(1, false), partly]
    if (path === '/clock') return { now: '2026-12-09T03:00:00Z', zone: 'Asia/Ho_Chi_Minh', demo: false, offsetSeconds: 0 }
    return []
  })
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient()}><MemoryRouter><App><PaymentsPage /></App></MemoryRouter></QueryClientProvider>))
  await act(async () => (Array.from(document.querySelectorAll('.ant-tabs-tab')).find((t) => t.textContent === 'Cần hoàn') as HTMLElement).click())
  await vi.waitFor(() => expect(buttons('Đã hoàn')).toHaveLength(2))
  // The queue's own table: the one whose rows carry the queue's students.
  const table = Array.from(document.querySelectorAll('.ant-table')).find((t) => t.textContent?.includes('SE180002'))!
  expect(Array.from(table.querySelectorAll('thead th')).map((th) => th.textContent)).toContain('Còn phải hoàn')
  const rows = Array.from(table.querySelectorAll('tbody tr.ant-table-row'))
  expect(rows[1].textContent).toMatch(/50\.000\s₫/)
  expect(rows[1].textContent).toMatch(/Đã hoàn 100\.000\s₫ \/ 150\.000\s₫/)
  expect(rows[0].textContent).not.toContain('Đã hoàn 0')
})
