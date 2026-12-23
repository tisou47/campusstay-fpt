// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api, ApiErrorResponse } from '../api/client'
import type { RoomChangeRequest } from '../api/types'
import { RoomChangesPage } from './RoomChangesPage'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn(), blobUrl: vi.fn(async () => 'blob:x') }))

const move: RoomChangeRequest = {
  id: 1, code: 'DP-000001', kind: 'MOVE', status: 'PENDING', studentCode: 'SE180001', studentName: 'Nguyễn Văn A',
  bedLabel: 'DOM_A-101 / B1', roomTypeName: 'Phòng 4 người', partnerCode: null, partnerName: null, partnerBedLabel: null,
  wantedRoomTypeId: 2, wantedRoomTypeName: 'Phòng 2 người', reason: 'Phòng ồn', respondBy: null, decisionNote: null,
  createdAt: '2026-11-02T14:15:00Z', decidedAt: null,
}
const swap: RoomChangeRequest = {
  ...move, id: 2, code: 'DP-000002', kind: 'SWAP', wantedRoomTypeId: null, wantedRoomTypeName: null,
  partnerCode: 'SE180002', partnerName: 'Trần Văn B', partnerBedLabel: 'DOM_A-102 / B2',
}
const targets = [{ bedSpaceId: 11, label: 'DOM_A-201 / B1', roomTypeId: 2, roomTypeName: 'Phòng 2 người', price: 4200000, occupants: 1, diff: 250000 }]

let root: Root
let requests: RoomChangeRequest[]
beforeEach(() => {
  const media = { matches: false, addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {} }
  vi.stubGlobal('matchMedia', () => media)
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  requests = [move, swap]
  vi.mocked(api).mockImplementation(async (path: string) => {
    if (path.startsWith('/admin/room-changes?')) return { items: requests, total: requests.length, page: 0, size: 20 }
    if (path === '/admin/bookings/41/inspection-items') {
      return [{ assetId: 1, code: 'WARDROBE', name: 'Tủ', category: 'Nội thất', scope: 'PERSONAL', condition: 'OK', damagePrice: 1200000 }]
    }
    const id = /^\/admin\/room-changes\/(\d+)/.exec(path)?.[1]
    if (id) {
      const request = requests.find((r) => r.id === Number(id))!
      return { request, bookingId: 41, targets: request.kind === 'MOVE' && request.status === 'PENDING' ? targets : [] }
    }
    return []
  })
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
  vi.mocked(api).mockReset()
})

const render = async () => {
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient()}><MemoryRouter><App><RoomChangesPage /></App></MemoryRouter></QueryClientProvider>))
  await vi.waitFor(() => expect(document.body.textContent).toContain('DP-000001'))
}
const button = (text: string) =>
  [...document.querySelectorAll('button')].find((b) => b.textContent?.replace(/\s/g, '') === text.replace(/\s/g, ''))
const open = async (id: number) => {
  await act(async () => (document.querySelector(`[data-testid="open-${id}"]`) as HTMLElement).click())
  await vi.waitFor(() => expect(document.body.textContent).toContain('Phòng ồn'))
}
const choose = async (label: string, option: string) => {
  const select = document.querySelector(`[aria-label="${label}"]`)!.closest('.ant-select') as HTMLElement
  await act(async () => { select.dispatchEvent(new MouseEvent('mousedown', { bubbles: true })) })
  const item = await vi.waitFor(() => {
    const o = [...document.querySelectorAll('.ant-select-item-option')].find((e) => e.textContent?.includes(option)) as HTMLElement
    expect(o).toBeTruthy()
    return o
  })
  await act(async () => item.click())
}
const posts = (suffix: string) => vi.mocked(api).mock.calls.filter(([p, i]) => String(p).endsWith(suffix) && i?.method === 'POST')
const detailReads = (id: number) => vi.mocked(api).mock.calls.filter(([p, i]) => p === `/admin/room-changes/${id}` && !i).length

test('lists requests with code, kind, student, partner and status', async () => {
  await render()
  for (const text of ['Chuyển phòng', 'Hoán đổi', 'SE180001', 'DOM_A-101 / B1', 'Phòng 2 người', 'SE180002', 'Chờ duyệt']) {
    expect(document.body.textContent).toContain(text)
  }
})

test('filters go to the server', async () => {
  await render()
  await choose('Trạng thái', 'Bị từ chối')
  await choose('Loại đơn', 'Hoán đổi')
  await vi.waitFor(() => expect(vi.mocked(api).mock.calls.some(([p]) =>
    String(p).includes('status=REJECTED') && String(p).includes('kind=SWAP'))).toBe(true))
})

test('approving a move needs a bed and the old room record, and posts both', async () => {
  await render()
  await open(1)
  await act(async () => button('Duyệt')!.click())
  await vi.waitFor(() => expect(button('Duyệt và chuyển')).toBeTruthy())
  expect(button('Duyệt và chuyển')!.disabled).toBe(true)
  await choose('Giường mới', 'DOM_A-201 / B1')
  expect(document.body.textContent).toContain('Thu thêm')
  expect(button('Duyệt và chuyển')!.disabled).toBe(true)
  const broken = await vi.waitFor(() => {
    const r = [...document.querySelectorAll('.ant-modal .ant-radio-button-wrapper')].find((e) => e.textContent === 'Hỏng') as HTMLElement
    expect(r).toBeTruthy()
    return r
  })
  await act(async () => broken.click())
  await act(async () => button('Duyệt và chuyển')!.click())
  await vi.waitFor(() => expect(posts('/1/approve')).toHaveLength(1))
  expect(JSON.parse(posts('/1/approve')[0][1]!.body as string)).toEqual({
    bedSpaceId: 11, oldRoom: { items: [{ code: 'WARDROBE', condition: 'DAMAGED' }], photoIds: [] },
  })
})

test('the record at the new bed asks about the things of that bed', async () => {
  await render()
  await open(1)
  await act(async () => button('Duyệt')!.click())
  await vi.waitFor(() => expect(button('Duyệt và chuyển')).toBeTruthy())
  await act(async () => (document.querySelector('.ant-modal input[type="checkbox"]') as HTMLElement).click())
  await vi.waitFor(() => expect(document.body.textContent).toContain('Chọn giường mới để hiện các món cần kiểm'))
  await choose('Giường mới', 'DOM_A-201 / B1')
  await vi.waitFor(() => expect(vi.mocked(api).mock.calls.some(([p]) => p === '/admin/bookings/41/inspection-items?bedSpaceId=11')).toBe(true))
})

test('approving a swap asks first, then posts an empty body', async () => {
  await render()
  await open(2)
  await act(async () => button('Duyệt')!.click())
  await vi.waitFor(() => expect(button('Duyệt và hoán đổi')).toBeTruthy())
  expect(posts('/2/approve')).toHaveLength(0)
  await act(async () => button('Duyệt và hoán đổi')!.click())
  await vi.waitFor(() => expect(posts('/2/approve')).toHaveLength(1))
  expect(JSON.parse(posts('/2/approve')[0][1]!.body as string)).toEqual({})
})

test('rejecting needs a reason', async () => {
  await render()
  await open(1)
  await act(async () => button('Từ chối')!.click())
  const box = await vi.waitFor(() => {
    const t = document.querySelector('textarea[aria-label="Lý do từ chối"]') as HTMLTextAreaElement | null
    expect(t).toBeTruthy()
    return t!
  })
  await act(async () => button('Gửi từ chối')!.click())
  expect(posts('/reject')).toHaveLength(0)
  await act(async () => {
    Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype, 'value')!.set!.call(box, ' Hết giường ')
    box.dispatchEvent(new Event('input', { bubbles: true }))
  })
  await act(async () => button('Gửi từ chối')!.click())
  await vi.waitFor(() => expect(posts('/1/reject')).toHaveLength(1))
  expect(JSON.parse(posts('/1/reject')[0][1]!.body as string)).toEqual({ note: 'Hết giường' })
})

test('a refused approval reloads the request', async () => {
  const base = vi.mocked(api).getMockImplementation()!
  vi.mocked(api).mockImplementation(async (path: string, init?: RequestInit) => {
    if (path.endsWith('/approve')) throw new ApiErrorResponse(409, 'REQUEST_STALE', 'Lượt ở của một bên đã thay đổi', null)
    return base(path, init)
  })
  await render()
  await open(2)
  await act(async () => button('Duyệt')!.click())
  await vi.waitFor(() => expect(button('Duyệt và hoán đổi')).toBeTruthy())
  const before = detailReads(2)
  await act(async () => button('Duyệt và hoán đổi')!.click())
  await vi.waitFor(() => expect(detailReads(2)).toBeGreaterThan(before))
})

test('a request cancelled meanwhile closes the approval dialog', async () => {
  const base = vi.mocked(api).getMockImplementation()!
  vi.mocked(api).mockImplementation(async (path: string, init?: RequestInit) => {
    if (path.endsWith('/approve')) {
      requests = [move, { ...swap, status: 'CANCELLED' }]
      throw new ApiErrorResponse(409, 'REQUEST_CLOSED', 'Đơn này đã thay đổi, hãy tải lại', null)
    }
    return base(path, init)
  })
  await render()
  await open(2)
  await act(async () => button('Duyệt')!.click())
  await vi.waitFor(() => expect(button('Duyệt và hoán đổi')).toBeTruthy())
  await act(async () => button('Duyệt và hoán đổi')!.click())
  await vi.waitFor(() => expect(document.querySelector('.ant-modal-wrap:not([style*="display: none"]) .ant-modal:not(.ant-zoom-leave)')).toBeNull())
})

test('a decided request has no buttons and shows the note', async () => {
  requests = [{ ...move, status: 'REJECTED', decisionNote: 'Hết giường' }]
  await render()
  await open(1)
  expect(button('Duyệt')).toBeUndefined()
  expect(button('Từ chối')).toBeUndefined()
  expect(document.body.textContent).toContain('Hết giường')
})
