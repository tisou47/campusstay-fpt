// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api, ApiErrorResponse } from '../api/client'
import type { UtilityRun } from '../api/types'
import { useAuth } from '../auth/AuthContext'
import { UtilityPeriodsPage } from './UtilityPeriodsPage'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))
vi.mock('../auth/AuthContext', () => ({ useAuth: vi.fn(() => ({ user: { roles: ['DORM_MANAGER'] } })) }))

const RUN: UtilityRun = {
  id: 7, termId: 1, termName: 'FALL2026', months: ['2026-09-01', '2026-10-01', '2026-11-01', '2026-12-01'],
  status: 'OPEN', splitMode: null, elecPrice: null, waterPrice: null, previewedAt: null, issuedAt: null,
  totalAmount: 0, roomsOver: 0, invoiceCount: 0, emptyRoomsWithUsage: [],
}

let root: Root
beforeEach(() => {
  const media = { matches: false, addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {} }
  vi.stubGlobal('matchMedia', () => media)
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  vi.mocked(useAuth).mockReturnValue({ user: { roles: ['DORM_MANAGER'] } } as unknown as ReturnType<typeof useAuth>)
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
})

async function render(run: UtilityRun) {
  vi.mocked(api).mockImplementation(async (path: string, init?: RequestInit) => {
    if (path === '/admin/utility-runs/7/preview' && init?.method === 'POST') {
      throw new ApiErrorResponse(422, 'MISSING_READINGS', 'Chưa nhập chỉ số: DOM_A-101 tháng 10/2026', {
        rooms: [{ roomId: 3, buildingCode: 'DOM_A', roomNumber: '101', month: '2026-10-01' }],
      })
    }
    if (path === '/admin/utility-runs') return [run]
    return []
  })
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient()}><App><UtilityPeriodsPage /></App></QueryClientProvider>))
  await act(async () => (Array.from(document.querySelectorAll('.ant-tabs-tab')).find((t) => t.textContent === 'Điện nước theo kỳ') as HTMLElement).click())
}

const button = (text: string) =>
  Array.from(document.querySelectorAll<HTMLButtonElement>('button')).find((b) => b.textContent?.replace(/\s/g, '') === text.replace(/\s/g, ''))

test('xem trước thiếu chỉ số thì liệt kê phòng và tháng', async () => {
  await render(RUN)
  await vi.waitFor(() => expect(button('Xem trước')).toBeDefined())
  await act(async () => button('Xem trước')!.click())
  await vi.waitFor(() => expect(document.body.textContent).toContain('DOM_A-101 tháng 10/2026'))
  expect(document.querySelector('.ant-alert-error')?.textContent).toContain('DOM_A-101 tháng 10/2026')
})

test('đợt đã phát hành không còn nút Phát hành', async () => {
  await render({ ...RUN, status: 'ISSUED', splitMode: 'NIGHTS', elecPrice: 2500, waterPrice: 10000, totalAmount: 180000, invoiceCount: 4 })
  await vi.waitFor(() => expect(document.body.textContent).toContain('Đã phát hành'))
  expect(button('Phát hành')).toBeUndefined()
  expect(button('Xem trước')).toBeUndefined()
})
