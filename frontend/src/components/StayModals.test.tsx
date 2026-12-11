// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api } from '../api/client'
import type { Booking } from '../api/types'
import { CheckOutModal } from './StayModals'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))

const SETTLEMENT = {
  bookingStatus: 'CHECKED_OUT', depositAmount: 500000, defaultDamage: 0, damageAmount: 0, unpaidUtilityAmount: 0,
  roomRefundAmount: 0, refundAmount: 461000, damageInvoiceAmount: 0, continuing: false, changedItems: [],
  overstayDays: 1, overstayAmount: 39000, overstayInvoiceAmount: 0,
}

let root: Root
beforeEach(() => {
  const media = { matches: false, addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {} }
  vi.stubGlobal('matchMedia', () => media)
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  vi.mocked(api).mockImplementation(async (path: string) => (path.endsWith('/preview') ? SETTLEMENT : []))
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  vi.unstubAllGlobals()
})

test('an overstay check-out shows the numbers first and needs photo and reason only to send', async () => {
  const booking = { id: 1, status: 'OVERSTAY' } as Booking
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient()}><App><CheckOutModal booking={booking} onClose={() => {}} /></App></QueryClientProvider>))
  const ok = () => document.querySelector<HTMLButtonElement>('.ant-modal-footer .ant-btn-primary')!
  expect(ok().textContent).toBe('Tính quyết toán')
  expect(ok().disabled).toBe(false)
  await act(async () => ok().click())
  await vi.waitFor(() => expect(ok().textContent).toBe('Lập biên bản và gửi bảng kê'))
  expect(document.body.textContent).toContain('Tiền ở quá hạn (1 ngày)')
  expect(ok().disabled).toBe(true)
})
