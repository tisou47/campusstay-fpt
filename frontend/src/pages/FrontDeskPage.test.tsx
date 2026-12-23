// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api } from '../api/client'
import type { Booking } from '../api/types'
import { useAuth } from '../auth/AuthContext'
import { FrontDeskPage } from './FrontDeskPage'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))
vi.mock('../auth/AuthContext', () => ({ useAuth: vi.fn() }))

const booking: Booking = {
  id: 42, studentId: 7, studentCode: 'SE200035', fullName: 'Phạm Bình', gender: 'MALE', academicStatus: 'ACTIVE',
  termId: 2, termName: 'Spring2027', termStatus: 'ACTIVE', startDate: '2027-01-05', endDate: '2027-05-30',
  status: 'CHECKOUT_REVIEW', checkInDate: '2027-01-05', checkOutDate: null, bedSpaceId: 11, buildingCode: 'DOM_A',
  roomNumber: '202', bedLabel: 'B1', roomTypeId: 1, roomTypeName: 'Phòng 4 người', previousBookingId: null, note: null, terminationReason: null, leaveBy: null,
}

let root: Root
beforeEach(() => {
  const media = { matches: false, addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {} }
  vi.stubGlobal('matchMedia', () => media)
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  vi.mocked(api).mockImplementation(async (path: string) => {
    if (path.startsWith('/admin/front-desk')) return [booking]
    if (path.endsWith('/dispute')) return new Promise(() => {})
    return []
  })
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
})

const button = (text: string) =>
  Array.from(document.querySelectorAll<HTMLButtonElement>('button')).find((b) => b.textContent?.replace(/\s/g, '') === text)
const search = async (role: string) => {
  vi.mocked(useAuth).mockReturnValue({ user: { roles: [role] } } as unknown as ReturnType<typeof useAuth>)
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient()}><MemoryRouter><App><FrontDeskPage /></App></MemoryRouter></QueryClientProvider>))
  const input = document.querySelector<HTMLInputElement>('input[placeholder^="MSSV"]')!
  const setValue = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')!.set!
  await act(async () => {
    setValue.call(input, 'SE20')
    input.dispatchEvent(new Event('input', { bubbles: true }))
  })
  await act(async () => button('Tìm')!.click())
  await vi.waitFor(() => expect(document.body.textContent).toContain('SE200035'))
}

test('quản lý mở được bồi thường từ quầy khi chờ sinh viên xác nhận (dòng 71)', async () => {
  await search('DORM_MANAGER')
  expect(button('Bồithường')).toBeTruthy()
  await act(async () => button('Bồithường')!.click())
  await vi.waitFor(() => expect(vi.mocked(api)).toHaveBeenCalledWith('/admin/bookings/42/dispute'))
})

test('thẻ nhận phòng muộn chỉ có ở nhân viên KTX và quản lý', async () => {
  const tab = () => Array.from(document.querySelectorAll('[role=tab]')).some((t) => t.textContent === 'Nhận phòng muộn')
  await search('SUPER_ADMIN')
  expect(tab()).toBe(false)
  await act(async () => root.render(null))
  await search('DORM_STAFF')
  expect(tab()).toBe(true)
})

test('nhân viên quầy không có nút bồi thường', async () => {
  await search('DORM_STAFF')
  expect(button('Bồithường')).toBeUndefined()
})

test('thẻ buộc rời ghi vì sao: bảo lưu, thôi học, quá hạn rời', async () => {
  vi.mocked(useAuth).mockReturnValue({ user: { roles: ['DORM_STAFF'] } } as unknown as ReturnType<typeof useAuth>)
  vi.mocked(api).mockImplementation(async (path: string) => {
    if (path === '/clock') return { now: '2027-02-10T03:00:00Z', zone: 'Asia/Ho_Chi_Minh', demo: false, offsetSeconds: 0 }
    if (path !== '/admin/forced-checkouts') return []
    return [
      { ...booking, id: 1, academicStatus: 'RESERVED' },
      { ...booking, id: 2, academicStatus: 'DROPPED', terminationReason: 'SCHOOL', leaveBy: '2027-02-20' },
      { ...booking, id: 3, terminationReason: 'DISCIPLINE', leaveBy: '2027-02-09' },
    ]
  })
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient()}><MemoryRouter initialEntries={['/front-desk?tab=forced']}><App><FrontDeskPage /></App></MemoryRouter></QueryClientProvider>))
  const row = (id: number) => document.querySelector(`tr[data-row-key='${id}']`)?.textContent
  await vi.waitFor(() => expect(row(3)).toContain('Quá hạn rời 09/02/2027'))
  expect(row(1)).toContain('Bảo lưu')
  expect(row(2)).toContain('Thôi học')
  expect(row(2)).not.toContain('Quá hạn rời')
})

test('thẻ ngày gia đình chỉ có ở nhân viên KTX và quản lý', async () => {
  const tab = () => Array.from(document.querySelectorAll('[role=tab]')).some((t) => t.textContent === 'Ngày gia đình')
  await search('SUPER_ADMIN')
  expect(tab()).toBe(false)
  await act(async () => root.render(null))
  await search('DORM_STAFF')
  expect(tab()).toBe(true)
  await act(async () => root.render(null))
  await search('DORM_MANAGER')
  expect(tab()).toBe(true)
})
