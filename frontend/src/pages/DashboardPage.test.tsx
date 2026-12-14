// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api, ApiErrorResponse } from '../api/client'
import type { OccupancyBucket } from '../api/types'
import { useAuth } from '../auth/AuthContext'
import { DashboardPage } from './DashboardPage'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))
vi.mock('../auth/AuthContext', () => ({ useAuth: vi.fn() }))

/** A money figure of exactly zero, e.g. "0 ₫" (not the tail of "1.500.000 ₫"). */
const ZERO_VND = /(?<![\d.])0\s₫/

const bucket: OccupancyBucket = {
  key: 'TOTAL', label: 'Toàn KTX', gender: null, usableBeds: 200, checkedIn: 30, assigned: 0, vacant: 170,
  maintenanceBeds: 14, staffOnlyBeds: 2, rate: 15,
}
const debts = {
  total: 1500000, overdue: 500000, notDue: 1000000, byKind: { REGISTRATION: 0, UTILITY: 1500000, DAMAGE: 0, ROOM_DIFF: 0, OVERSTAY: 0 },
  debtors: { items: [], total: 0, page: 0, size: 10 },
}
let moneyUp = false

let root: Root
beforeEach(() => {
  moneyUp = false
  const media = { matches: false, addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {} }
  vi.stubGlobal('matchMedia', () => media)
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  vi.mocked(useAuth).mockReturnValue({ user: { roles: ['DORM_MANAGER'] } } as unknown as ReturnType<typeof useAuth>)
  vi.mocked(api).mockImplementation(async (path: string) => {
    if (path.startsWith('/dashboard/revenue') || path.startsWith('/dashboard/debts')) {
      if (!moneyUp) throw new ApiErrorResponse(500, 'INTERNAL_ERROR', 'Đã có lỗi xảy ra', null)
      if (path.startsWith('/dashboard/debts')) return debts
      return { term: { id: 1, name: 'Fall2026', status: 'OPEN' }, total: 2000000, byKind: {}, pendingRefund: 0, months: [] }
    }
    if (path.startsWith('/dashboard/occupancy')) return { term: { id: 1, name: 'Fall2026', status: 'OPEN' }, total: bucket, buildings: [], roomTypes: [] }
    if (path.startsWith('/dashboard/applications')) return { term: null, byStatus: {}, quota: [] }
    if (path === '/admin/refund-queue') return [{ id: 1, amount: 300000 }]
    return []
  })
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
})

const render = () => act(async () => root.render(
  <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
    <MemoryRouter><App><DashboardPage /></App></MemoryRouter>
  </QueryClientProvider>))
const retryButtons = () => Array.from(document.querySelectorAll('button')).filter((b) => b.textContent?.replace(/\s/g, '') === 'Thửlại')

test('tải tiền thu và công nợ lỗi thì báo lỗi, không hiện 0 ₫; thẻ khác vẫn có số', async () => {
  await render()
  await vi.waitFor(() => expect(retryButtons().length).toBeGreaterThanOrEqual(2))
  expect(document.body.textContent).not.toMatch(ZERO_VND)
  expect(document.body.textContent).toContain('Không tải được')
  expect(document.body.textContent).toContain('15,0%')
  expect(document.body.textContent).toMatch(/300\.000\s₫/)
})

test('bấm Thử lại khi máy chủ đã trở lại thì hiện số', async () => {
  await render()
  await vi.waitFor(() => expect(retryButtons().length).toBeGreaterThanOrEqual(2))
  moneyUp = true
  await act(async () => retryButtons().forEach((b) => b.click()))
  await vi.waitFor(() => expect(document.body.textContent).toMatch(/1\.500\.000\s₫/))
  expect(document.body.textContent).toMatch(/2\.000\.000\s₫/)
  expect(retryButtons()).toHaveLength(0)
})

test('chưa có kỳ và chưa có phòng thì các thẻ nói rõ vì sao trống', async () => {
  await render()
  await vi.waitFor(() => expect(document.body.textContent).toContain('Chưa có kỳ nào để xem đơn đăng ký.'))
  expect(document.body.textContent).toContain('Chưa có tòa nhà hay loại phòng nào.')
  expect(document.body.textContent).not.toContain('Suất còn trống: —')
})

test('biểu đồ và thẻ tiền thu ghi rõ phạm vi của từng cái (dòng 51)', async () => {
  moneyUp = true
  await render()
  await vi.waitFor(() => expect(document.body.textContent).toMatch(/2\.000\.000\s₫/))
  expect(document.body.textContent).toContain('Dòng tiền 6 tháng gần nhất của cả KTX (mọi kỳ)')
  expect(document.body.textContent).toContain('Chỉ tính kỳ đang chọn')
})

test('đang tải thì thẻ tiền thu không có tên kỳ cụt "Tiền thu kỳ "', async () => {
  const base = vi.mocked(api).getMockImplementation()!
  vi.mocked(api).mockImplementation(async (path: string, init?: RequestInit) =>
    path.startsWith('/dashboard/revenue') || path.startsWith('/dashboard/occupancy') ? new Promise(() => {}) : base(path, init))
  await render()
  const titles = Array.from(document.querySelectorAll('.ant-card .ant-typography')).map((t) => t.textContent)
  expect(titles).toContain('Tiền thu')
  expect(titles.some((t) => /^Tiền thu kỳ\s*$/.test(t ?? ''))).toBe(false)
})
