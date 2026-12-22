// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api } from '../api/client'
import type { Booking, LateCheckIn, LateCheckInRequest } from '../api/types'
import { useAuth } from '../auth/AuthContext'
import { FrontDeskPage } from './FrontDeskPage'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))
vi.mock('../auth/AuthContext', () => ({ useAuth: vi.fn() }))

const CLOCK = { now: '2027-01-15T03:00:00Z', zone: 'Asia/Ho_Chi_Minh', demo: false, offsetSeconds: 0 }
const PENDING: LateCheckInRequest = {
  id: 7, bookingId: 42, studentCode: 'SE200035', fullName: 'Phạm Bình', room: 'DOM_A-202', bedLabel: 'B1', termName: 'Spring2027',
  reason: 'Đi thực tập ở Đà Nẵng tới cuối tháng', requestedOn: '2027-01-25', deadline: '2027-01-18', latest: '2027-02-01',
  status: 'PENDING', approvedOn: null, decisionNote: null, createdByStudent: true, createdAt: '2027-01-14T02:00:00Z', decidedAt: null,
}
const REJECTED: LateCheckInRequest = {
  ...PENDING, id: 8, studentCode: 'SE200036', fullName: 'Lê An', bookingId: null, room: null, bedLabel: null, deadline: null, latest: null,
  status: 'REJECTED', decisionNote: 'Không có giấy xác nhận thực tập', createdByStudent: false, decidedAt: '2027-01-14T05:00:00Z',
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

const open = async (role: string, tab: string, data: Record<string, unknown>) => {
  vi.mocked(useAuth).mockReturnValue({ user: { roles: [role] } } as unknown as ReturnType<typeof useAuth>)
  vi.mocked(api).mockImplementation(async (path: string, init?: RequestInit) => {
    if (init?.method === 'POST') return undefined
    if (path === '/clock') return CLOCK
    return data[path] ?? []
  })
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter initialEntries={[`/front-desk?tab=${tab}`]}><App><FrontDeskPage /></App></MemoryRouter>
    </QueryClientProvider>))
}
const lists = { '/admin/late-checkins?status=PENDING': [PENDING], '/admin/late-checkins?status=DECIDED': [REJECTED] }
const button = (text: string, scope: ParentNode = document) =>
  Array.from(scope.querySelectorAll<HTMLButtonElement>('button')).find((b) => b.textContent?.replace(/\s/g, '') === text.replace(/\s/g, ''))
const row = (id: number) => document.querySelector(`tr[data-row-key='${id}']`)
const posts = (path: string) => vi.mocked(api).mock.calls.filter(([p, i]) => p === path && i?.method === 'POST').map(([, i]) => JSON.parse(i!.body as string))
const modal = () => document.querySelector<HTMLElement>('.ant-modal-wrap:not([style*="display: none"]) .ant-modal')!
const openPicker = async () => {
  const el = modal().querySelector<HTMLInputElement>('.ant-picker input')!
  await act(async () => {
    el.dispatchEvent(new MouseEvent('mousedown', { bubbles: true }))
    el.focus()
    el.click()
  })
  await vi.waitFor(() => expect(document.querySelectorAll('.ant-picker-cell').length).toBeGreaterThan(0))
}
const cell = (day: string) => document.querySelector(`.ant-picker-cell[title="${day}"]`)!
const type = async (el: HTMLTextAreaElement, text: string) => {
  await act(async () => {
    Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype, 'value')!.set!.call(el, text)
    el.dispatchEvent(new Event('input', { bubbles: true }))
  })
}

test('nhận phòng muộn: đơn chờ và đơn đã quyết định, kèm lý do và ai ghi', async () => {
  await open('DORM_MANAGER', 'late', lists)
  await vi.waitFor(() => expect(row(7)?.textContent).toContain('SE200035'))
  expect(row(7)!.textContent).toContain('25/01/2027')
  expect(row(7)!.textContent).toContain('18/01/2027')
  expect(row(8)!.textContent).toContain('Từ chối')
  expect(row(8)!.textContent).toContain('Cán bộ ghi hộ')
  // Pending first.
  const keys = [...document.querySelectorAll('tr[data-row-key]')].map((r) => r.getAttribute('data-row-key'))
  expect(keys.indexOf('7')).toBeLessThan(keys.indexOf('8'))
})

test('duyệt: điền sẵn ngày sinh viên xin, chặn ngày ngoài giới hạn', async () => {
  await open('DORM_MANAGER', 'late', lists)
  await vi.waitFor(() => expect(button('Duyệt', row(7)!)).toBeTruthy())
  await act(async () => button('Duyệt', row(7)!)!.click())
  await vi.waitFor(() => expect(modal().querySelector<HTMLInputElement>('.ant-picker input')!.value).toBe('25/01/2027'))
  await openPicker()
  expect(cell('2027-01-18').className).toContain('ant-picker-cell-disabled')
  expect(cell('2027-02-02').className).toContain('ant-picker-cell-disabled')
  expect(cell('2027-01-19').className).not.toContain('ant-picker-cell-disabled')
  expect(cell('2027-02-01').className).not.toContain('ant-picker-cell-disabled')
  await act(async () => button('Duyệt', modal())!.click())
  await vi.waitFor(() => expect(posts('/admin/late-checkins/7/approve')).toEqual([{ until: '2027-01-25' }]))
})

test('từ chối phải có lý do từ 10 ký tự', async () => {
  await open('DORM_MANAGER', 'late', lists)
  await vi.waitFor(() => expect(button('Từ chối', row(7)!)).toBeTruthy())
  await act(async () => button('Từ chối', row(7)!)!.click())
  const note = await vi.waitFor(() => {
    const el = modal()?.querySelector<HTMLTextAreaElement>('textarea')
    expect(el).toBeTruthy()
    return el!
  })
  await type(note, 'Không rõ')
  await act(async () => button('Từ chối', modal())!.click())
  await vi.waitFor(() => expect(modal().textContent).toContain('Ít nhất 10 ký tự'))
  expect(posts('/admin/late-checkins/7/reject')).toEqual([])
  await type(note, 'Không có giấy xác nhận')
  await act(async () => button('Từ chối', modal())!.click())
  await vi.waitFor(() => expect(posts('/admin/late-checkins/7/reject')).toEqual([{ note: 'Không có giấy xác nhận' }]))
})

test('nhân viên xem được danh sách nhưng không duyệt, không từ chối', async () => {
  await open('DORM_STAFF', 'late', lists)
  await vi.waitFor(() => expect(row(7)?.textContent).toContain('SE200035'))
  expect(button('Duyệt')).toBeUndefined()
  expect(button('Từ chối')).toBeUndefined()
})

const booking = {
  id: 42, studentId: 7, studentCode: 'SE200035', fullName: 'Phạm Bình', gender: 'MALE', academicStatus: 'ACTIVE',
  termId: 2, termName: 'Spring2027', termStatus: 'ACTIVE', startDate: '2027-01-04', endDate: '2027-04-30',
  status: 'ASSIGNED', checkInDate: null, checkOutDate: null, bedSpaceId: 11, buildingCode: 'DOM_A',
  roomNumber: '202', bedLabel: 'B1', roomTypeId: 1, roomTypeName: 'Phòng 4 người', previousBookingId: null, note: null, terminationReason: null, leaveBy: null,
} as Booking
const late = (l: Partial<LateCheckIn>): LateCheckIn => ({
  canRequest: false, earliest: null, latest: null, status: null, requestedOn: null, approvedOn: null, decisionNote: null, ...l,
})
const noShows = {
  '/admin/upcoming-no-shows': [
    { booking, deadline: '2027-01-18', lateCheckIn: late({ canRequest: true, earliest: '2027-01-19', latest: '2027-02-01' }) },
    { booking: { ...booking, id: 43, studentCode: 'SE200036' }, deadline: '2027-01-18', lateCheckIn: late({ status: 'PENDING', requestedOn: '2027-01-25' }) },
  ],
}

test('sắp no-show: ghi đơn xin muộn hộ sinh viên, chỉ chọn được ngày trong giới hạn', async () => {
  await open('DORM_STAFF', 'no-show', noShows)
  await vi.waitFor(() => expect(row(42)).not.toBeNull())
  expect(button('Ghi đơn xin muộn', row(43)!)).toBeUndefined()
  expect(row(43)!.textContent).toContain('Chờ duyệt đến muộn')
  await act(async () => button('Ghi đơn xin muộn', row(42)!)!.click())
  await vi.waitFor(() => expect(modal()?.textContent).toContain('Mỗi kỳ chỉ xin được một lần'))
  await openPicker()
  expect(cell('2027-01-18').className).toContain('ant-picker-cell-disabled')
  expect(cell('2027-02-02').className).toContain('ant-picker-cell-disabled')
  await act(async () => (cell('2027-01-25').querySelector('.ant-picker-cell-inner') as HTMLElement).click())
  await type(modal().querySelector('textarea')!, 'Sinh viên ốm, có giấy viện')
  await act(async () => button('Gửi đơn', modal())!.click())
  await vi.waitFor(() => expect(posts('/admin/late-checkins')).toEqual([{ bookingId: 42, reason: 'Sinh viên ốm, có giấy viện', requestedOn: '2027-01-25' }]))
})
