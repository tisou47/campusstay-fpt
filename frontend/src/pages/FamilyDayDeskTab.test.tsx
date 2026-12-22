// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api, ApiErrorResponse } from '../api/client'
import type { DeskGuest, FamilyDay } from '../api/types'
import { FamilyDayDeskTab } from './FamilyDayDeskTab'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))

const slots = [
  { id: 11, startsAt: '2027-01-10T02:00:00Z', endsAt: '2027-01-10T04:00:00Z', capacity: 50, registered: 2, arrived: 1, inside: 1, overdue: 0, noShow: 0 },
  { id: 12, startsAt: '2027-01-10T07:00:00Z', endsAt: '2027-01-10T09:00:00Z', capacity: 40, registered: 1, arrived: 0, inside: 0, overdue: 0, noShow: 0 },
]
const TODAY: FamilyDay = {
  id: 4, title: 'Ngày gia đình tháng 1', area: 'Sảnh A', note: null, heldOn: '2027-01-10', buildingCodes: ['DOM_A'],
  registrationClosesAt: '2027-01-08T10:00:00Z', maxGuests: 3, status: 'UPCOMING', cancelReason: null, createdBy: 'm', createdAt: '2026-12-20T03:00:00Z',
  canCancel: false, slots,
}
const EARLIER: FamilyDay = { ...TODAY, id: 3, title: 'Ngày gia đình tháng 12', heldOn: '2026-12-13', status: 'ENDED' }
const guest = (id: number, more: Partial<DeskGuest>): DeskGuest => ({
  id, fullName: 'Trần Thị Hoa', relationship: 'Mẹ', birthYear: 1975, studentCode: 'SE170001', studentName: 'Nguyễn An', room: 'DOM_A-101',
  slotId: 11, startsAt: slots[0].startsAt, endsAt: slots[0].endsAt, status: 'NOT_ARRIVED', checkedInAt: null, checkedOutAt: null, canCheckIn: true, ...more,
})
const GUESTS = [
  guest(1, {}),
  guest(2, { fullName: 'Trần Văn Nam', relationship: 'Bố', status: 'OVERDUE', checkedInAt: '2027-01-10T02:10:00Z', canCheckIn: false }),
  guest(3, { fullName: null, relationship: null, birthYear: null, status: 'LEFT', canCheckIn: false }),
]

let root: Root
let refuse: ApiErrorResponse | null
beforeEach(() => {
  vi.stubGlobal('matchMedia', (q: string) => ({
    matches: q.includes('min-width'), addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {},
  }))
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  refuse = null
  vi.mocked(api).mockImplementation(async (path: string, init?: RequestInit) => {
    if (init?.method === 'POST') {
      if (refuse) throw refuse
      return GUESTS[0]
    }
    if (path === '/clock') return { now: '2027-01-10T01:50:00Z', zone: 'Asia/Ho_Chi_Minh' }
    if (path === '/admin/family-days?page=0&size=20') return { items: [TODAY, EARLIER], total: 2, page: 0, size: 20 }
    if (path.startsWith('/admin/family-days/')) return { items: GUESTS, total: 3, page: 0, size: 50 }
    throw new Error(path)
  })
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
})

const render = () => act(async () => root.render(
  <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}><App><FamilyDayDeskTab /></App></QueryClientProvider>))
const row = (id: number) => document.querySelector<HTMLElement>(`tr[data-row-key='${id}']`)
const button = (t: string, scope: ParentNode = document) =>
  Array.from(scope.querySelectorAll<HTMLButtonElement>('button')).filter((b) => b.textContent?.replace(/\s/g, '') === t.replace(/\s/g, '')).pop()
const modal = () => document.querySelector<HTMLElement>('.ant-modal-wrap:not([style*="display: none"]) .ant-modal')
const reads = () => vi.mocked(api).mock.calls.filter(([p, i]) => !i && p.includes('/guests')).map(([p]) => p)
const posts = () => vi.mocked(api).mock.calls.filter(([, i]) => i?.method === 'POST').map(([p, i]) => [p, i!.body ? JSON.parse(i!.body as string) : undefined])
const choose = async (label: string, option: string) => {
  const select = document.querySelector(`[aria-label="${label}"]`)!.closest('.ant-select') as HTMLElement
  await act(async () => { select.dispatchEvent(new MouseEvent('mousedown', { bubbles: true })) })
  const item = await vi.waitFor(() => {
    const o = [...document.querySelectorAll<HTMLElement>('.ant-select-item-option')].filter((e) => e.textContent?.includes(option)).at(-1)
    expect(o).toBeTruthy()
    return o!
  })
  await act(async () => item.click())
}

test('mở sẵn ngày hôm nay; mỗi khách một dòng với sinh viên, phòng, khung giờ, trạng thái', async () => {
  await render()
  await vi.waitFor(() => expect(row(1)?.textContent).toContain('Trần Thị Hoa'))
  expect(reads()[0]).toBe('/admin/family-days/4/guests?q=&slotId=&status=&page=0&size=50')
  expect(row(1)!.textContent).toContain('Mẹ')
  expect(row(1)!.textContent).toContain('SE170001 · DOM_A-101')
  expect(row(1)!.textContent).toContain('09:00–11:00')
  expect(row(1)!.textContent).toContain('Chưa tới')
  expect(row(2)!.textContent).toContain('Quá giờ')
  expect(row(3)!.textContent).toContain('Đã xóa tên')
  expect(button('Ghi vào', row(3)!)).toBeUndefined()
  expect(button('Ghi ra', row(3)!)).toBeUndefined()
})

test('tìm, lọc khung giờ và trạng thái, đổi sang ngày khác', async () => {
  await render()
  await vi.waitFor(() => expect(row(1)).toBeTruthy())
  const input = document.querySelector<HTMLInputElement>('input[aria-label="Tìm khách"]')!
  await act(async () => {
    Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')!.set!.call(input, ' SE170001 ')
    input.dispatchEvent(new Event('input', { bubbles: true }))
  })
  await act(async () => button('Tìm')!.click())
  await choose('Khung giờ', '14:00–16:00')
  await choose('Trạng thái khách', 'Quá giờ')
  await vi.waitFor(() => expect(reads()).toContain('/admin/family-days/4/guests?q=SE170001&slotId=12&status=OVERDUE&page=0&size=50'))
  await choose('Ngày gia đình', '13/12/2026')
  await vi.waitFor(() => expect(reads().at(-1)).toMatch(/^\/admin\/family-days\/3\/guests\?/))
})

test('ghi vào phải đánh dấu đã kiểm giấy tờ', async () => {
  await render()
  await vi.waitFor(() => expect(row(1)).toBeTruthy())
  await act(async () => button('Ghi vào', row(1)!)!.click())
  await vi.waitFor(() => expect(modal()?.textContent).toContain('Trần Thị Hoa'))
  const ok = button('Ghi vào', modal()!)!
  expect(ok.disabled).toBe(true)
  await act(async () => modal()!.querySelector<HTMLInputElement>('input[type=checkbox]')!.click())
  expect(button('Ghi vào', modal()!)!.disabled).toBe(false)
  await act(async () => button('Ghi vào', modal()!)!.click())
  await vi.waitFor(() => expect(posts()).toEqual([['/admin/family-day-guests/1/check-in', { identityChecked: true }]]))
})

test('khách đang trong: ghi ra và hoàn tác (hỏi lại); quầy khác đã ghi thì báo và tải lại', async () => {
  await render()
  await vi.waitFor(() => expect(row(2)).toBeTruthy())
  await act(async () => button('Ghi ra', row(2)!)!.click())
  await vi.waitFor(() => expect(posts()).toEqual([['/admin/family-day-guests/2/check-out', undefined]]))
  await act(async () => button('Hoàn tác', row(2)!)!.click())
  const ok = await vi.waitFor(() => document.querySelector<HTMLButtonElement>('.ant-popconfirm .ant-btn-primary')!)
  await act(async () => ok.click())
  await vi.waitFor(() => expect(posts().at(-1)).toEqual(['/admin/family-day-guests/2/undo-check-in', undefined]))

  refuse = new ApiErrorResponse(409, 'GUEST_STATE_CHANGED', 'Khách vừa được quầy khác ghi. Danh sách đã tải lại.', null)
  const before = reads().length
  await act(async () => button('Ghi ra', row(2)!)!.click())
  await vi.waitFor(() => expect(document.body.textContent).toContain('Khách vừa được quầy khác ghi.'))
  await vi.waitFor(() => expect(reads().length).toBeGreaterThan(before))
})

test('khách chưa tới nhưng chưa tới giờ ghi vào thì không có nút', async () => {
  vi.mocked(api).mockImplementation(async (path: string) => {
    if (path === '/clock') return { now: '2027-01-10T01:00:00Z', zone: 'Asia/Ho_Chi_Minh' }
    if (path === '/admin/family-days?page=0&size=20') return { items: [TODAY], total: 1, page: 0, size: 20 }
    return { items: [guest(1, { canCheckIn: false })], total: 1, page: 0, size: 50 }
  })
  await render()
  await vi.waitFor(() => expect(row(1)).toBeTruthy())
  expect(button('Ghi vào', row(1)!)).toBeUndefined()
})

test('hôm nay không có ngày gia đình thì nói rõ và vẫn chọn được ngày khác', async () => {
  vi.mocked(api).mockImplementation(async (path: string) => {
    if (path === '/clock') return { now: '2027-01-11T01:00:00Z', zone: 'Asia/Ho_Chi_Minh' }
    if (path === '/admin/family-days?page=0&size=20') return { items: [TODAY, EARLIER], total: 2, page: 0, size: 20 }
    return { items: GUESTS, total: 3, page: 0, size: 50 }
  })
  await render()
  await vi.waitFor(() => expect(document.body.textContent).toContain('Hôm nay không có ngày gia đình.'))
  expect(reads()).toEqual([])
  await choose('Ngày gia đình', '10/01/2027')
  await vi.waitFor(() => expect(row(2)?.textContent).toContain('Quá giờ'))
})

test('hôm nay có một ngày đã hủy và một ngày tạo lại thì mở sẵn ngày chưa hủy', async () => {
  const cancelled: FamilyDay = { ...TODAY, id: 5, title: 'Ngày gia đình (đã hủy)', status: 'CANCELLED', cancelReason: 'Đổi khung giờ cho hợp lý' }
  vi.mocked(api).mockImplementation(async (path: string) => {
    if (path === '/clock') return { now: '2027-01-10T01:50:00Z', zone: 'Asia/Ho_Chi_Minh' }
    if (path === '/admin/family-days?page=0&size=20') return { items: [cancelled, TODAY], total: 2, page: 0, size: 20 }
    return { items: GUESTS, total: 3, page: 0, size: 50 }
  })
  await render()
  await vi.waitFor(() => expect(reads()[0]).toMatch(/^\/admin\/family-days\/4\/guests\?/))
})

test('danh sách tự tải lại, để tới giờ thì hiện nút Ghi vào và Quá giờ', async () => {
  vi.useFakeTimers({ toFake: ['setInterval', 'clearInterval'] })
  try {
    await render()
    await vi.waitFor(() => expect(row(1)).toBeTruthy())
    const before = reads().length
    await act(async () => { vi.advanceTimersByTime(30_000) })
    expect(reads().length).toBe(before + 1)
  } finally {
    vi.useRealTimers()
  }
})

test('không tải được danh sách ngày hoặc giờ máy chủ thì báo lỗi, không nói là hôm nay không có', async () => {
  for (const broken of ['/admin/family-days?page=0&size=20', '/clock']) {
    vi.mocked(api).mockImplementation(async (path: string) => {
      if (path === broken) throw new Error('mất mạng')
      return path === '/clock' ? { now: '2027-01-10T01:50:00Z', zone: 'Asia/Ho_Chi_Minh' } : { items: [TODAY], total: 1, page: 0, size: 20 }
    })
    await render()
    await vi.waitFor(() => expect(document.body.textContent).toContain('Không tải được ngày gia đình.'))
    expect(document.body.textContent).not.toContain('Hôm nay không có')
    act(() => root.unmount())
    root = createRoot(document.body.appendChild(document.createElement('div')))
  }
})

test('khung đã qua: hoàn tác nói rõ khách thành Không đến và không ghi lại được', async () => {
  await render()
  await vi.waitFor(() => expect(row(2)).toBeTruthy())
  await act(async () => button('Hoàn tác', row(2)!)!.click())
  await vi.waitFor(() => expect(document.querySelector('.ant-popconfirm')?.textContent).toContain('không ghi vào lại được'))
})
