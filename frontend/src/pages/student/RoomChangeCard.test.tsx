// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api, ApiErrorResponse } from '../../api/client'
import type { RoomChangeItem, RoomChangeOptions, RoomChangeRequest } from '../../api/types'
import { RoomChangeCard } from './RoomChangeCard'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))

const request: RoomChangeRequest = {
  id: 1, code: 'DP-000001', kind: 'MOVE', status: 'PENDING', studentCode: 'SE180001', studentName: 'Nguyễn Văn A',
  bedLabel: 'DOM_A-101 / B1', roomTypeName: 'Phòng 4 người', partnerCode: null, partnerName: null, partnerBedLabel: null,
  wantedRoomTypeId: null, wantedRoomTypeName: null, reason: 'Phòng ồn', respondBy: null, decisionNote: null,
  createdAt: '2026-11-02T14:15:00Z', decidedAt: null,
}
const invitation: RoomChangeItem = {
  request: { ...request, kind: 'SWAP', status: 'INVITED', partnerCode: 'SE180002', partnerName: 'Trần Văn B',
    partnerBedLabel: 'DOM_A-102 / B2', respondBy: '2026-11-05T13:00:00Z' },
  incoming: true, actions: ['ACCEPT', 'DECLINE'],
}

let root: Root
let items: RoomChangeItem[]
let options: RoomChangeOptions
beforeEach(() => {
  const media = { matches: false, addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {} }
  vi.stubGlobal('matchMedia', () => media)
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  items = []
  options = { canSend: true, blockedReason: null, roomTypes: [
    { roomTypeId: 4, name: 'Phòng 4 người', price: 3000000, diff: 0 }, { roomTypeId: 2, name: 'Phòng 2 người', price: 4200000, diff: 250000 }] }
  vi.mocked(api).mockImplementation(async (path: string, init?: RequestInit) => {
    if (path === '/me/room-changes/options') return options
    if (path === '/me/room-changes' && !init?.method) return items
    return { request, incoming: false, actions: ['CANCEL'] }
  })
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
  vi.mocked(api).mockReset()
})

const render = async (living = true) => act(async () => root.render(
  <QueryClientProvider client={new QueryClient()}><App><RoomChangeCard living={living} /></App></QueryClientProvider>))
const button = (text: string) =>
  [...document.querySelectorAll('button')].find((b) => b.textContent?.replace(/\s/g, '') === text.replace(/\s/g, ''))
const ready = (text: string) => vi.waitFor(() => {
  expect(button(text)).toBeTruthy()
  expect(button(text)!.disabled).toBe(false)
  return button(text)!
})
const setText = async (label: string, value: string) => {
  const el = document.querySelector(`[aria-label="${label}"]`) as HTMLInputElement | HTMLTextAreaElement
  const proto = el instanceof HTMLTextAreaElement ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype
  await act(async () => {
    Object.getOwnPropertyDescriptor(proto, 'value')!.set!.call(el, value)
    el.dispatchEvent(new Event('input', { bubbles: true }))
  })
}
const posts = (suffix: string) => vi.mocked(api).mock.calls.filter(([p, i]) => String(p).endsWith(suffix) && i?.method === 'POST')
const openForm = async () => {
  await render()
  const b = await ready('Xin đổi phòng')
  await act(async () => b.click())
  await vi.waitFor(() => expect(button('Gửi đơn')).toBeTruthy())
}

test('a blocked student sees why and cannot open the form', async () => {
  options = { ...options, canSend: false, blockedReason: 'Hãy thanh toán hóa đơn quá hạn trước khi xin đổi phòng' }
  await render()
  await vi.waitFor(() => expect(document.body.textContent).toContain('Hãy thanh toán hóa đơn quá hạn'))
  expect(button('Xin đổi phòng')!.disabled).toBe(true)
})

test('a move request shows the price difference and posts the wanted type', async () => {
  await openForm()
  expect(document.body.textContent).toContain('Nếu phải trả thêm, bạn nhận hóa đơn hạn 7 ngày khi đơn được duyệt.')
  await act(async () => button('Gửi đơn')!.click())
  expect(posts('/me/room-changes')).toHaveLength(0)
  expect(document.body.textContent).toContain('Nhập lý do')

  const select = document.querySelector('[aria-label="Loại phòng mong muốn"]')!.closest('.ant-select') as HTMLElement
  await act(async () => { select.dispatchEvent(new MouseEvent('mousedown', { bubbles: true })) })
  const option = await vi.waitFor(() => {
    const o = [...document.querySelectorAll('.ant-select-item-option')].find((e) => e.textContent?.includes('Phòng 2 người')) as HTMLElement
    expect(o).toBeTruthy()
    return o
  })
  expect(option.textContent).toContain('Thu thêm')
  await act(async () => option.click())
  await setText('Lý do', ' Phòng ồn ')
  await act(async () => button('Gửi đơn')!.click())
  await vi.waitFor(() => expect(posts('/me/room-changes')).toHaveLength(1))
  expect(JSON.parse(posts('/me/room-changes')[0][1]!.body as string)).toEqual({ kind: 'MOVE', reason: 'Phòng ồn', wantedRoomTypeId: 2 })
})

test('a swap invitation needs a student code and posts it trimmed', async () => {
  await openForm()
  await act(async () => (document.querySelector('input[value="SWAP"]') as HTMLInputElement).click())
  await setText('Lý do', 'Gần lớp')
  await act(async () => button('Gửi đơn')!.click())
  expect(posts('/me/room-changes')).toHaveLength(0)
  await setText('MSSV của bạn muốn hoán đổi', ' SE180002 ')
  await act(async () => button('Gửi đơn')!.click())
  await vi.waitFor(() => expect(posts('/me/room-changes')).toHaveLength(1))
  expect(JSON.parse(posts('/me/room-changes')[0][1]!.body as string)).toEqual({ kind: 'SWAP', reason: 'Gần lớp', partnerStudentCode: 'SE180002' })
})

test('accepting an invitation asks first and names both beds', async () => {
  items = [invitation]
  await render()
  const b = await ready('Đồng ý')
  expect(document.body.textContent).toContain('Nguyễn Văn A')
  await act(async () => b.click())
  await vi.waitFor(() => expect(button('Đồng ý hoán đổi')).toBeTruthy())
  expect(document.body.textContent).toContain('bạn chuyển sang giường DOM_A-101 / B1')
  expect(posts('/accept')).toHaveLength(0)
  await act(async () => button('Đồng ý hoán đổi')!.click())
  await vi.waitFor(() => expect(posts('/me/room-changes/1/accept')).toHaveLength(1))
})

test('an invitation can be declined', async () => {
  items = [invitation]
  await render()
  const b = await ready('Từ chối')
  await act(async () => b.click())
  await vi.waitFor(() => expect(button('Từ chối lời mời')).toBeTruthy())
  await act(async () => button('Từ chối lời mời')!.click())
  await vi.waitFor(() => expect(posts('/me/room-changes/1/decline')).toHaveLength(1))
})

test('cancelling asks first; a refusal reloads the list', async () => {
  items = [{ request, incoming: false, actions: ['CANCEL'] }]
  const base = vi.mocked(api).getMockImplementation()!
  vi.mocked(api).mockImplementation(async (path: string, init?: RequestInit) => {
    if (path.endsWith('/cancel')) throw new ApiErrorResponse(409, 'REQUEST_CLOSED', 'Đơn này đã thay đổi, hãy tải lại', null)
    return base(path, init)
  })
  await render()
  const b = await ready('Hủy đơn')
  await act(async () => b.click())
  await vi.waitFor(() => expect(button('Đồng ý hủy')).toBeTruthy())
  expect(posts('/cancel')).toHaveLength(0)
  const reads = () => vi.mocked(api).mock.calls.filter(([p, i]) => p === '/me/room-changes' && !i).length
  const before = reads()
  await act(async () => button('Đồng ý hủy')!.click())
  await vi.waitFor(() => expect(reads()).toBeGreaterThan(before))
})

test('without a stay: old requests stay visible, no send button; nothing at all hides the card', async () => {
  await render(false)
  await vi.waitFor(() => expect(document.body.textContent).not.toContain('Đổi phòng'))
  act(() => root.unmount())
  root = createRoot(document.body.appendChild(document.createElement('div')))
  items = [{ request: { ...request, status: 'REJECTED', decisionNote: 'Hết giường' }, incoming: false, actions: [] }]
  await render(false)
  await vi.waitFor(() => expect(document.body.textContent).toContain('Hết giường'))
  expect(button('Xin đổi phòng')).toBeUndefined()
})

test('without a stay a failed load says so instead of hiding the card', async () => {
  vi.mocked(api).mockRejectedValue(new ApiErrorResponse(400, 'X', 'Lỗi', null))
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}><App><RoomChangeCard living={false} /></App></QueryClientProvider>))
  await vi.waitFor(() => expect(document.body.textContent).toContain('Không tải được đơn đổi phòng.'))
})
