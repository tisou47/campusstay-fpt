// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api } from '../api/client'
import type { Booking } from '../api/types'
import { useAuth } from '../auth/AuthContext'
import { CheckOutModal, SettlementTable } from './StayModals'
import type { Settlement } from '../api/types'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))
vi.mock('../auth/AuthContext', () => ({ useAuth: vi.fn(() => ({ user: { roles: ['DORM_STAFF'] } })) }))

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

const CLOCK = { now: '2026-12-09T03:00:00Z', zone: 'Asia/Ho_Chi_Minh', demo: false, offsetSeconds: 0 }

async function renderEarlyLeave(roles: string[]) {
  vi.mocked(api).mockImplementation(async (path: string) => (path === '/clock' ? CLOCK : path.endsWith('/preview') ? SETTLEMENT : []))
  vi.mocked(useAuth).mockReturnValue({ user: { roles } } as unknown as ReturnType<typeof useAuth>)
  const booking = { id: 2, status: 'CHECKED_IN', endDate: '2027-02-07' } as Booking
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient()}><App><CheckOutModal booking={booking} onClose={() => {}} /></App></QueryClientProvider>))
}

test('hiện ô chọn lý do khi rời trước hạn', async () => {
  await renderEarlyLeave(['DORM_STAFF'])
  await vi.waitFor(() => expect(document.body.textContent).toContain('Lý do rời trước hạn'))
  const ok = document.querySelector<HTMLButtonElement>('.ant-modal-footer .ant-btn-primary')!
  expect(ok.disabled).toBe(true)
})

test('nhân viên quầy không thấy lựa chọn "Nhà trường"', async () => {
  await renderEarlyLeave(['DORM_STAFF'])
  await vi.waitFor(() => expect(document.querySelector('.leave-reason')).not.toBeNull())
  await act(async () => {
    document.querySelector('.leave-reason')!.dispatchEvent(new MouseEvent('mousedown', { bubbles: true }))
  })
  await vi.waitFor(() => expect(document.body.textContent).toContain('Kỷ luật, chấm dứt dịch vụ'))
  expect(document.body.textContent).not.toContain('Lý do khách quan từ nhà trường')
})

test('quản lý thấy lựa chọn "Nhà trường"', async () => {
  await renderEarlyLeave(['DORM_MANAGER'])
  await vi.waitFor(() => expect(document.querySelector('.leave-reason')).not.toBeNull())
  await act(async () => {
    document.querySelector('.leave-reason')!.dispatchEvent(new MouseEvent('mousedown', { bubbles: true }))
  })
  await vi.waitFor(() => expect(document.body.textContent).toContain('Lý do khách quan từ nhà trường'))
})

test('bảng kê mới không còn dòng cọc; bảng kê cũ vẫn hiện', async () => {
  const fresh = { ...SETTLEMENT, depositAmount: 0, refundAmount: 0 } as unknown as Settlement
  await act(async () => root.render(<SettlementTable s={fresh} statement />))
  expect(document.body.textContent).not.toContain('cọc')
  await act(async () => root.render(<SettlementTable s={SETTLEMENT as unknown as Settlement} statement />))
  expect(document.body.textContent).toContain('Hoàn cọc')
})

test('bảng kê ghi điện nước tính sau khi kết thúc kỳ', async () => {
  await act(async () => root.render(<SettlementTable s={SETTLEMENT as unknown as Settlement} statement />))
  expect(document.body.textContent).toContain('Điện nước tính sau khi kết thúc kỳ')
})

test('bảng kê cũ trừ nợ điện nước vào cọc thì không ghi "tính sau khi kết thúc kỳ"', async () => {
  const old = { ...SETTLEMENT, unpaidUtilityAmount: 120000 } as unknown as Settlement
  await act(async () => root.render(<SettlementTable s={old} />))
  expect(document.body.textContent).toContain('Nợ điện nước')
  expect(document.body.textContent).not.toContain('Điện nước tính sau khi kết thúc kỳ')
})

test('có quyết định buộc rời thì lý do điền sẵn và khóa, nhân viên tính được ngay cả lý do nhà trường', async () => {
  vi.mocked(api).mockImplementation(async (path: string) => (path === '/clock' ? CLOCK : path.endsWith('/preview') ? SETTLEMENT : []))
  vi.mocked(useAuth).mockReturnValue({ user: { roles: ['DORM_STAFF'] } } as unknown as ReturnType<typeof useAuth>)
  const booking = { id: 3, status: 'CHECKED_IN', endDate: '2027-02-07', terminationReason: 'SCHOOL', leaveBy: '2026-12-15' } as Booking
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient()}><App><CheckOutModal booking={booking} onClose={() => {}} /></App></QueryClientProvider>))
  await vi.waitFor(() => expect(document.querySelector('.leave-reason.ant-select-disabled')?.textContent).toContain('Lý do khách quan từ nhà trường'))
  const ok = document.querySelector<HTMLButtonElement>('.ant-modal-footer .ant-btn-primary')!
  expect(ok.disabled).toBe(false)
  await act(async () => ok.click())
  const sent = vi.mocked(api).mock.calls.find(([p]) => p === '/admin/bookings/3/check-out/preview')
  expect(JSON.parse(sent![1]!.body as string).leaveReason).toBe('SCHOOL')
})
