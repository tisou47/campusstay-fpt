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
  lines: [], payment: null, transactions: [], simulateEnabled: false, note: null, utility: [],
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
