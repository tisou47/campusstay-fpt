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
  roomNumber: '202', bedLabel: 'B1', roomTypeId: 1, roomTypeName: 'Phòng 4 người', previousBookingId: null, note: null,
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

test('nhân viên quầy không có nút bồi thường', async () => {
  await search('DORM_STAFF')
  expect(button('Bồithường')).toBeUndefined()
})
