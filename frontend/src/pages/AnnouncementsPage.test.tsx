// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api, ApiErrorResponse } from '../api/client'
import type { AdminAnnouncement } from '../api/types'
import { categoryLabel } from '../lib/announcement'
import { AnnouncementsPage } from './AnnouncementsPage'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))

const water: AdminAnnouncement = {
  id: 1, category: 'OPERATIONS', audience: 'BUILDINGS', buildingCodes: ['DOM_A', 'DOM_B'], title: 'Cúp nước', body: 'Sáng thứ Bảy\nTừ 8 giờ',
  pinned: true, status: 'ACTIVE', createdBy: 'Quản lý A', createdAt: '2026-11-02T14:15:00Z', expiresOn: '2026-11-07', removedAt: null, readCount: 12,
}
const old: AdminAnnouncement = {
  ...water, id: 2, category: 'RULES', audience: 'ALL', buildingCodes: [], title: 'Tin cũ', pinned: false, status: 'REMOVED', expiresOn: null, readCount: 3,
}

let root: Root
let base: (path: string, init?: RequestInit) => Promise<unknown>
beforeEach(() => {
  const media = { matches: false, addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {} }
  vi.stubGlobal('matchMedia', () => media)
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  base = async (path, init) => {
    if (path.startsWith('/admin/announcements?')) return { items: [water, old], total: 2, page: 0, size: 20 }
    if (path === '/admin/buildings') return [{ id: 7, code: 'DOM_A', name: 'Tòa A', note: null, active: true }]
    if (path.endsWith('/unpin')) return { ...water, pinned: false }
    if (path.endsWith('/remove')) return { ...water, status: 'REMOVED' }
    if (init?.method === 'POST') return water
    return []
  }
  vi.mocked(api).mockImplementation(base as typeof api)
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
  vi.mocked(api).mockReset()
})

const text = () => document.body.textContent
const render = async () => {
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient()}><MemoryRouter><App><AnnouncementsPage /></App></MemoryRouter></QueryClientProvider>))
  await vi.waitFor(() => expect(text()).toContain('Tin cũ'))
}
const squash = (s?: string | null) => s?.replace(/\s/g, '')
const button = (label: string) => [...document.querySelectorAll('button')].filter((b) => squash(b.textContent) === squash(label)).at(-1)
const click = async (label: string) => {
  const b = await vi.waitFor(() => { expect(button(label)).toBeTruthy(); return button(label)! })
  await act(async () => b.click())
}
const open = (id: number) => act(async () => (document.querySelector(`[data-testid="open-${id}"]`) as HTMLElement).click())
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
const type = (label: string, value: string) => act(async () => {
  const el = document.querySelector(`[aria-label="${label}"]`) as HTMLInputElement | HTMLTextAreaElement
  Object.getOwnPropertyDescriptor(Object.getPrototypeOf(el), 'value')!.set!.call(el, value)
  el.dispatchEvent(new Event('input', { bubbles: true }))
})
const posts = (path: string) => vi.mocked(api).mock.calls.filter(([p, i]) => p === path && i?.method === 'POST')
const listReads = () => vi.mocked(api).mock.calls.filter(([p]) => String(p).startsWith('/admin/announcements?')).length
const WARNING = 'Tin sẽ được đẩy tới điện thoại của sinh viên trong nhóm nhận. Gỡ tin không thu hồi được thông báo đã đẩy.'

test('bảng hiện loại, nhóm nhận, trạng thái, hạn, số người đọc và nhãn Ghim', async () => {
  await render()
  for (const t of ['Cúp nước', 'Ghim', 'Vận hành', 'Tòa DOM_A, DOM_B', 'Đang hiện', '07/11/2026', '12', 'Nội quy', 'Mọi sinh viên', 'Đã gỡ']) {
    expect(text()).toContain(t)
  }
})

test('lọc trạng thái gửi lên máy chủ', async () => {
  await render()
  await choose('Trạng thái', 'Đã gỡ hoặc hết hạn')
  await vi.waitFor(() => expect(vi.mocked(api).mock.calls.some(([p]) => String(p).includes('status=CLOSED'))).toBe(true))
})

test('thiếu tiêu đề hoặc chưa chọn tòa thì chưa gửi', async () => {
  await render()
  await click('Đăng tin')
  expect(document.querySelector('[aria-label="Tòa nhận tin"]')).toBeNull()
  await choose('Nhóm nhận', 'các tòa đã chọn')
  await click('Tiếp tục')
  await vi.waitFor(() => expect(text()).toContain('Nhập tiêu đề'))
  expect(text()).toContain('Chọn ít nhất một tòa')
  expect(text()).not.toContain(WARNING)
  expect(posts('/admin/announcements')).toHaveLength(0)
})

test('hỏi lại rồi mới đăng, bấm hai lần chỉ gửi một', async () => {
  await render()
  await click('Đăng tin')
  await choose('Loại tin', 'Tài chính')
  await choose('Nhóm nhận', 'các tòa đã chọn')
  await choose('Tòa nhận tin', 'DOM_A')
  await type('Tiêu đề', ' Thu tiền điện ')
  await type('Nội dung', 'Hạn 15/11')
  await click('Tiếp tục')
  await vi.waitFor(() => expect(text()).toContain(WARNING))
  expect(posts('/admin/announcements')).toHaveLength(0)
  let finish!: (v: unknown) => void
  vi.mocked(api).mockImplementation(((p: string, i?: RequestInit) =>
    p === '/admin/announcements' ? new Promise<unknown>((r) => { finish = r }) : base(p, i)) as typeof api)
  const yes = button('Đăng')!
  await act(async () => { yes.click(); yes.click() })
  expect(posts('/admin/announcements')).toHaveLength(1)
  expect(JSON.parse(posts('/admin/announcements')[0][1]!.body as string)).toEqual({
    category: 'FINANCE', audience: 'BUILDINGS', buildingIds: [7], title: ' Thu tiền điện ', body: 'Hạn 15/11', pinned: false, expiresOn: null,
  })
  await act(async () => finish(water))
  await vi.waitFor(() => expect(text()).toContain('Đã đăng tin'))
})

test('đăng lỗi thì giữ nguyên chữ đã gõ', async () => {
  await render()
  vi.mocked(api).mockImplementation((async (p: string, i?: RequestInit) => {
    if (p === '/admin/announcements') throw new ApiErrorResponse(422, 'EXPIRY_IN_PAST', 'Ngày hết hạn phải từ hôm nay trở đi', null)
    return base(p, i)
  }) as typeof api)
  await click('Đăng tin')
  await type('Tiêu đề', 'Thu tiền điện')
  await type('Nội dung', 'Hạn 15/11')
  await click('Tiếp tục')
  await click('Đăng')
  await vi.waitFor(() => expect(text()).toContain('Ngày hết hạn phải từ hôm nay trở đi'))
  expect((document.querySelector('[aria-label="Tiêu đề"]') as HTMLInputElement).value).toBe('Thu tiền điện')
})

test('ngăn chi tiết: bỏ ghim, gỡ thì hỏi lại; tin đã gỡ không có nút', async () => {
  await render()
  await open(1)
  await vi.waitFor(() => expect(text()).toContain('Sáng thứ Bảy'))
  await click('Bỏ ghim')
  await vi.waitFor(() => expect(posts('/admin/announcements/1/unpin')).toHaveLength(1))
  await vi.waitFor(() => expect(button('Ghim lên đầu')).toBeTruthy())
  await click('Gỡ tin')
  expect(posts('/admin/announcements/1/remove')).toHaveLength(0)
  await click('Đồng ý gỡ')
  await vi.waitFor(() => expect(posts('/admin/announcements/1/remove')).toHaveLength(1))
  await vi.waitFor(() => expect(button('Gỡ tin')).toBeUndefined())
  await open(2)
  expect(button('Ghim lên đầu')).toBeUndefined()
  expect(button('Gỡ tin')).toBeUndefined()
})

test('bị từ chối vì tin đã đóng thì tải lại danh sách', async () => {
  await render()
  vi.mocked(api).mockImplementation((async (p: string, i?: RequestInit) => {
    if (p.endsWith('/unpin')) throw new ApiErrorResponse(409, 'ANNOUNCEMENT_CLOSED', 'Tin này đã gỡ hoặc hết hạn, hãy tải lại', null)
    return base(p, i)
  }) as typeof api)
  await open(1)
  const before = listReads()
  await click('Bỏ ghim')
  await vi.waitFor(() => expect(text()).toContain('Tin này đã gỡ hoặc hết hạn'))
  await vi.waitFor(() => expect(listReads()).toBeGreaterThan(before))
})

test('đóng ngăn trước khi có trả lời thì ngăn không tự mở lại', async () => {
  await render()
  let finish!: (v: unknown) => void
  vi.mocked(api).mockImplementation(((p: string, i?: RequestInit) =>
    p.endsWith('/unpin') ? new Promise<unknown>((r) => { finish = r }) : base(p, i)) as typeof api)
  await open(1)
  await click('Bỏ ghim')
  await open(2)
  await act(async () => finish({ ...water, pinned: false }))
  await vi.waitFor(() => expect(text()).toContain('Đã bỏ ghim'))
  expect(document.querySelector('.ant-drawer-title')?.textContent).toBe('Tin cũ')
})

test('tiêu đề là một chuỗi dài thì được ngắt dòng ở bảng và ngăn chi tiết', async () => {
  await render()
  await open(1)
  const wraps = (e: Element | null | undefined) => (e as HTMLElement).style.overflowWrap
  expect(wraps(document.querySelector('[data-testid="open-1"]'))).toBe('anywhere')
  expect(wraps(document.querySelector('.ant-drawer-title')?.firstElementChild)).toBe('anywhere')
})

test('loại REGISTRATION có nhãn "Đăng ký" như đặc tả', () => {
  expect(categoryLabel('REGISTRATION')).toBe('Đăng ký')
})
