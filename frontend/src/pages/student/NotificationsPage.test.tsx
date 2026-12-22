// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api, ApiErrorResponse } from '../../api/client'
import type { Announcement, AppNotification } from '../../api/types'
import { NotificationsPage } from './NotificationsPage'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))

const water: Announcement = {
  id: 5, category: 'OPERATIONS', title: 'Cúp nước', body: 'Sáng thứ Bảy\nTừ 8 giờ', pinned: true, read: false, createdAt: '2026-11-02T14:15:00Z',
}
const mine: AppNotification = { id: 7, title: 'Hoàn cọc', body: 'Đã hoàn 500.000 đ', read: false, createdAt: '2026-11-01T01:00:00Z' }

let posts: Announcement[]
let personal: AppNotification[]
let fail: (path: string) => Error | null
let root: Root
beforeEach(() => {
  posts = [water]
  personal = [mine]
  fail = () => null
  vi.stubGlobal('matchMedia', () => ({ matches: false, addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {} }))
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  vi.mocked(api).mockImplementation((async (path: string, init?: RequestInit) => {
    const error = fail(path)
    if (error) throw error
    if (init?.method === 'POST') {
      posts = posts.map((p) => (path === `/me/announcements/${p.id}/read` ? { ...p, read: true } : p))
      personal = personal.map((n) => (path === `/me/notifications/${n.id}/read` ? { ...n, read: true } : n))
      return undefined
    }
    return path === '/me/announcements' ? posts : personal
  }) as typeof api)
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
  vi.mocked(api).mockReset()
})

const text = () => document.body.textContent ?? ''
const render = async (until: string) => {
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}><App><NotificationsPage /></App></QueryClientProvider>))
  await vi.waitFor(() => expect(text()).toContain(until))
}
const tap = (label: string) => act(async () =>
  ([...document.querySelectorAll('button, [role="button"]')].find((b) => b.textContent?.includes(label)) as HTMLElement).click())
const reads = (path: string) => vi.mocked(api).mock.calls.filter(([p, i]) => p === path && i?.method === 'POST').length
const loads = () => vi.mocked(api).mock.calls.filter(([p, i]) => p === '/me/announcements' && !i).length

test('Bảng tin đứng trên thông báo cá nhân; tin chưa đọc chỉ hiện tiêu đề', async () => {
  await render('Hoàn cọc')
  expect(text().indexOf('Bảng tin')).toBeLessThan(text().indexOf('Thông báo của bạn'))
  expect(text()).toContain('Chưa đọc')
  expect(text()).toContain('Ghim')
  expect(text()).not.toContain('Sáng thứ Bảy')
  expect(text()).toContain('Đã hoàn 500.000 đ')
})

test('mở tin thì hiện nội dung và tính đã đọc một lần', async () => {
  personal = []
  await render('Cúp nước')
  await tap('Cúp nước')
  await vi.waitFor(() => expect(text()).toContain('Sáng thứ Bảy\nTừ 8 giờ'))
  await vi.waitFor(() => expect(text()).not.toContain('Chưa đọc'))
  await tap('Cúp nước')
  await tap('Cúp nước')
  expect(reads('/me/announcements/5/read')).toBe(1)
})

test('tin đã đọc thì mở không gọi máy chủ', async () => {
  posts = [{ ...water, read: true }]
  await render('Cúp nước')
  await tap('Cúp nước')
  expect(text()).toContain('Sáng thứ Bảy')
  expect(reads('/me/announcements/5/read')).toBe(0)
})

test('bấm thông báo cá nhân chưa đọc thì tính đã đọc', async () => {
  posts = []
  await render('Hoàn cọc')
  await tap('Hoàn cọc')
  await vi.waitFor(() => expect(text()).not.toContain('Chưa đọc'))
  expect(reads('/me/notifications/7/read')).toBe(1)
})

test('tin vừa bị gỡ: báo lỗi và tải lại danh sách', async () => {
  await render('Cúp nước')
  fail = (p) => (p.endsWith('/5/read') ? new ApiErrorResponse(404, 'NOT_FOUND', 'Không tìm thấy dữ liệu', null) : null)
  posts = []
  const before = loads()
  await tap('Cúp nước')
  await vi.waitFor(() => expect(text()).toContain('Không tìm thấy dữ liệu'))
  await vi.waitFor(() => expect(loads()).toBeGreaterThan(before))
  await vi.waitFor(() => expect(text()).toContain('Chưa có tin nào.'))
})

test('một phần lỗi thì phần kia vẫn hiện', async () => {
  fail = (p) => (p === '/me/announcements' ? new Error('mất mạng') : null)
  await render('Không tải được bảng tin.')
  expect(text()).toContain('Hoàn cọc')
})

test('hai phần đều rỗng', async () => {
  posts = []
  personal = []
  await render('Chưa có tin nào.')
  expect(text()).toContain('Chưa có thông báo nào.')
})
