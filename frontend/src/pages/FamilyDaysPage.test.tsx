// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api } from '../api/client'
import type { FamilyDay } from '../api/types'
import { FamilyDaysPage } from './FamilyDaysPage'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))

const DAY: FamilyDay = {
  id: 4, title: 'Ngày gia đình tháng 1', area: 'Sảnh tầng 1 tòa A', note: null, heldOn: '2027-01-10', buildingCodes: ['DOM_A', 'DOM_B'],
  registrationClosesAt: '2027-01-08T10:00:00Z', maxGuests: 3, status: 'UPCOMING', cancelReason: null, createdBy: 'manager@fpt.edu.vn',
  createdAt: '2026-12-20T03:00:00Z', canCancel: true,
  slots: [
    { id: 11, startsAt: '2027-01-10T02:00:00Z', endsAt: '2027-01-10T04:00:00Z', capacity: 50, registered: 42, arrived: 30, inside: 12, overdue: 2, noShow: 5 },
    { id: 12, startsAt: '2027-01-10T07:00:00Z', endsAt: '2027-01-10T09:00:00Z', capacity: 40, registered: 10, arrived: 0, inside: 0, overdue: 0, noShow: 0 },
  ],
}
const CANCELLED: FamilyDay = { ...DAY, id: 3, title: 'Ngày gia đình tháng 12', status: 'CANCELLED', cancelReason: 'Mưa bão, dời lịch', canCancel: false }

let root: Root
beforeEach(() => {
  vi.stubGlobal('matchMedia', (q: string) => ({
    matches: q.includes('min-width'), addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {},
  }))
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  vi.mocked(api).mockImplementation(async (path: string, init?: RequestInit) => {
    if (init?.method === 'POST') return DAY
    if (path === '/admin/family-days?page=0&size=20') return { items: [DAY, CANCELLED], total: 2, page: 0, size: 20 }
    if (path === '/admin/family-days/4') return DAY
    if (path === '/admin/buildings') return [{ id: 1, code: 'DOM_A' }, { id: 2, code: 'DOM_B' }, { id: 3, code: 'DOM_C' }]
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
  <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
    <MemoryRouter><App><FamilyDaysPage /></App></MemoryRouter>
  </QueryClientProvider>))
const row = (id: number) => document.querySelector<HTMLElement>(`tr[data-row-key='${id}']`)
const button = (t: string, scope: ParentNode = document) =>
  Array.from(scope.querySelectorAll<HTMLButtonElement>('button')).filter((b) => b.textContent?.replace(/\s/g, '') === t.replace(/\s/g, '')).pop()
const modal = () => [...document.querySelectorAll<HTMLElement>('.ant-modal-wrap:not([style*="display: none"]) .ant-modal')].pop()!
const posts = (path: string) => vi.mocked(api).mock.calls.filter(([p, i]) => p === path && i?.method === 'POST').map(([, i]) => JSON.parse(i!.body as string))
const field = (label: string) => modal().querySelector<HTMLInputElement | HTMLTextAreaElement>(`[aria-label="${label}"]`)!
const type = (el: HTMLInputElement | HTMLTextAreaElement, value: string) => act(async () => {
  const proto = el instanceof HTMLTextAreaElement ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype
  Object.getOwnPropertyDescriptor(proto, 'value')!.set!.call(el, value)
  el.dispatchEvent(new Event('input', { bubbles: true }))
})
const pickDay = async (el: HTMLInputElement, day: string) => {
  await act(async () => {
    el.dispatchEvent(new MouseEvent('mousedown', { bubbles: true }))
    el.focus()
    Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')!.set!.call(el, day)
    el.dispatchEvent(new Event('input', { bubbles: true }))
  })
  await act(async () => { el.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', bubbles: true })) })
}

test('danh sách: ngày, tòa, trạng thái, số đã đăng ký trên số chỗ; ngày hủy kèm lý do', async () => {
  await render()
  await vi.waitFor(() => expect(row(4)?.textContent).toContain('Ngày gia đình tháng 1'))
  expect(row(4)!.textContent).toContain('10/01/2027')
  expect(row(4)!.textContent).toContain('DOM_A, DOM_B')
  expect(row(4)!.textContent).toContain('Sắp tới')
  expect(row(4)!.textContent).toContain('52/90')
  expect(row(3)!.textContent).toContain('Đã hủy')
  expect(row(3)!.textContent).toContain('Mưa bão, dời lịch')
})

test('chi tiết: số liệu từng khung giờ; hủy phải có lý do từ 10 ký tự', async () => {
  await render()
  await vi.waitFor(() => expect(row(4)).toBeTruthy())
  await act(async () => row(4)!.click())
  const drawer = await vi.waitFor(() => {
    const d = document.querySelector<HTMLElement>('.ant-drawer')
    expect(d?.textContent).toContain('09:00–11:00')
    return d!
  })
  const slot = drawer.querySelector(`tr[data-row-key='11']`)!
  expect([...slot.querySelectorAll('td')].map((td) => td.textContent)).toEqual(['09:00–11:00', '50', '42', '30', '12', '2', '5'])
  expect(drawer.textContent).toContain('manager@fpt.edu.vn')
  await act(async () => button('Hủy ngày', drawer)!.click())
  await vi.waitFor(() => expect(modal().querySelector('textarea')).toBeTruthy())
  await type(modal().querySelector('textarea')!, 'Mưa bão')
  await act(async () => button('Hủy ngày', modal())!.click())
  await vi.waitFor(() => expect(modal().textContent).toContain('Ít nhất 10 ký tự'))
  await type(modal().querySelector('textarea')!, '  Mưa bão, dời sang tháng sau  ')
  await act(async () => button('Hủy ngày', modal())!.click())
  await vi.waitFor(() => expect(posts('/admin/family-days/4/cancel')).toEqual([{ reason: 'Mưa bão, dời sang tháng sau' }]))
})

test('ngày không hủy được thì không có nút', async () => {
  vi.mocked(api).mockImplementation(async (path: string) =>
    path === '/admin/family-days/4' ? { ...DAY, canCancel: false } : { items: [DAY], total: 1, page: 0, size: 20 })
  await render()
  await vi.waitFor(() => expect(row(4)).toBeTruthy())
  await act(async () => row(4)!.click())
  await vi.waitFor(() => expect(document.querySelector('.ant-drawer')?.textContent).toContain('09:00–11:00'))
  expect(button('Hủy ngày')).toBeUndefined()
})

test('công bố: nhập đủ, nhiều tòa, hai khung giờ, hỏi lại rồi mới gửi đúng hợp đồng', async () => {
  await render()
  await act(async () => button('Công bố ngày mới')!.click())
  await vi.waitFor(() => expect(modal().textContent).toContain('DOM_C'))
  await type(field('Tên'), 'Ngày gia đình tháng 1')
  await type(field('Nơi tiếp'), 'Sảnh tầng 1 tòa A')
  await type(field('Ghi chú'), 'Mang theo giấy tờ')
  const box = (code: string) => [...modal().querySelectorAll('label')].find((l) => l.textContent === code)!.querySelector('input')!
  await act(async () => box('DOM_A').click())
  await act(async () => box('DOM_B').click())
  await pickDay(field('Ngày tổ chức') as HTMLInputElement, '10/01/2027')
  await pickDay(field('Ngày hết hạn đăng ký') as HTMLInputElement, '08/01/2027')
  await type(field('Giờ hết hạn đăng ký'), '17:00')
  await type(field('Số khách tối đa mỗi sinh viên'), '3')
  await type(field('Khung 1 bắt đầu'), '09:00')
  await type(field('Khung 1 kết thúc'), '11:00')
  await type(field('Khung 1 số khách'), '50')
  await act(async () => button('Thêm khung giờ', modal())!.click())
  await type(field('Khung 2 bắt đầu'), '14:00')
  await type(field('Khung 2 kết thúc'), '16:00')
  await type(field('Khung 2 số khách'), '40')
  await act(async () => button('Tiếp tục', modal())!.click())
  await vi.waitFor(() => expect(modal().textContent).toContain('Không sửa được sau khi công bố'))
  expect(posts('/admin/family-days')).toEqual([])
  await act(async () => button('Công bố', modal())!.click())
  await vi.waitFor(() => expect(posts('/admin/family-days')).toEqual([{
    title: 'Ngày gia đình tháng 1', area: 'Sảnh tầng 1 tòa A', note: 'Mang theo giấy tờ', buildingIds: [1, 2], heldOn: '2027-01-10',
    registrationClosesAt: '2027-01-08T10:00:00.000Z', maxGuests: 3,
    slots: [{ startsAt: '09:00', endsAt: '11:00', capacity: 50 }, { startsAt: '14:00', endsAt: '16:00', capacity: 40 }],
  }]))
})

test('công bố: thiếu tòa, giờ sai dạng, giờ kết thúc không sau giờ bắt đầu thì báo, không gửi; tối đa 12 khung', async () => {
  await render()
  await act(async () => button('Công bố ngày mới')!.click())
  await vi.waitFor(() => expect(modal().textContent).toContain('DOM_C'))
  await type(field('Khung 1 bắt đầu'), '9h')
  await type(field('Khung 1 kết thúc'), '08:00')
  await act(async () => button('Tiếp tục', modal())!.click())
  await vi.waitFor(() => expect(modal().textContent).toContain('Chọn ít nhất một tòa'))
  expect(modal().textContent).toContain('Giờ dạng 09:00')
  await type(field('Khung 1 bắt đầu'), '09:00')
  await act(async () => button('Tiếp tục', modal())!.click())
  await vi.waitFor(() => expect(modal().textContent).toContain('Kết thúc phải sau bắt đầu'))
  for (let i = 0; i < 11; i++) await act(async () => button('Thêm khung giờ', modal())!.click())
  expect(button('Thêm khung giờ', modal())!.disabled).toBe(true)
  expect(posts('/admin/family-days')).toEqual([])
})
