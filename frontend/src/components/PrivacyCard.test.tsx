// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api, download } from '../api/client'
import type { PrivacyStatus } from '../api/types'
import { PrivacyCard } from './PrivacyCard'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn(), download: vi.fn() }))

const FRESH: PrivacyStatus = { noticeVersion: '2026-12', readVersion: null, readAt: null, erasure: null, blockers: [] }

let root: Root
beforeEach(() => {
  // A 375px phone: no "(min-width: …)" breakpoint matches.
  vi.stubGlobal('matchMedia', () => ({ matches: false, addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {} }))
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
})

const render = async (status: PrivacyStatus) => {
  vi.mocked(api).mockImplementation(async (path: string, init?: RequestInit) => (init?.method === 'POST' ? undefined : path === '/me/privacy' ? status : undefined))
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}><App><PrivacyCard /></App></QueryClientProvider>))
  await vi.waitFor(() => expect(text()).toContain('Thông báo về dữ liệu cá nhân'))
}
const text = () => document.body.textContent ?? ''
const button = (t: string, scope: ParentNode = document) =>
  Array.from(scope.querySelectorAll<HTMLButtonElement>('button')).find((b) => b.textContent?.replace(/\s/g, '') === t.replace(/\s/g, ''))
const modal = () => document.querySelector<HTMLElement>('.ant-modal-wrap:not([style*="display: none"]) .ant-modal')
const posts = (path: string) => vi.mocked(api).mock.calls.filter(([p, i]) => p === path && i?.method === 'POST').map(([, i]) => JSON.parse(i!.body as string))

test('chưa đọc: đủ sáu đoạn của thông báo; bấm Tôi đã đọc thì gửi đúng phiên bản nhận được', async () => {
  await render(FRESH)
  for (const head of ['KTX giữ gì:', 'Để làm gì:', 'Ai xem được:', 'Giữ bao lâu:', 'Phần không xóa được:', 'Quyền của bạn:']) expect(text()).toContain(head)
  expect(text()).toContain('Bản sao lưu cũ tự hết hạn sau 30 ngày.')
  expect(text()).toContain('ảnh phòng khi nhận, trả, kiểm tra và sửa chữa; họ tên, quan hệ và năm sinh của người thân bạn đăng ký ngày gia đình (tự xóa, mặc định sau 90 ngày).')
  await act(async () => button('Tôi đã đọc')!.click())
  await vi.waitFor(() => expect(posts('/me/privacy/notice')).toEqual([{ version: '2026-12' }]))
})

test('đã đọc phiên bản hiện tại thì không còn nút', async () => {
  await render({ ...FRESH, readVersion: '2026-12', readAt: '2026-12-20T03:00:00Z' })
  expect(button('Tôi đã đọc')).toBeUndefined()
  expect(text()).toContain('Bạn đã đọc')
})

test('tải dữ liệu dùng hàm tải có kèm phiên đăng nhập', async () => {
  await render(FRESH)
  await act(async () => button('Tải dữ liệu của tôi')!.click())
  expect(vi.mocked(download)).toHaveBeenCalledWith('/me/privacy/export', 'du-lieu-cua-toi.json')
})

test('xin xóa: hỏi lại với đúng hậu quả rồi mới gửi', async () => {
  await render(FRESH)
  await act(async () => button('Yêu cầu xóa dữ liệu')!.click())
  await vi.waitFor(() => expect(modal()?.textContent).toContain('Bạn không đăng nhập được nữa và không khôi phục được.'))
  expect(modal()!.textContent).toContain('Hóa đơn, lượt ở, ảnh và nhật ký vẫn được giữ kèm MSSV.')
  expect(posts('/me/privacy/erasure')).toEqual([])
  const area = modal()!.querySelector('textarea')!
  await act(async () => {
    Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype, 'value')!.set!.call(area, '  Em đã ra trường  ')
    area.dispatchEvent(new Event('input', { bubbles: true }))
  })
  await act(async () => button('Gửi yêu cầu', modal()!)!.click())
  await vi.waitFor(() => expect(posts('/me/privacy/erasure')).toEqual([{ reason: 'Em đã ra trường' }]))
})

test('còn ràng buộc thì khóa nút và ghi lý do', async () => {
  await render({ ...FRESH, blockers: ['Bạn còn giữ giường ở KTX', 'Còn hóa đơn chưa trả'] })
  expect(button('Yêu cầu xóa dữ liệu')!.disabled).toBe(true)
  expect(text()).toContain('Bạn còn giữ giường ở KTX')
  expect(text()).toContain('Còn hóa đơn chưa trả')
})

test('đang chờ thì báo, không gửi thêm; bị từ chối thì hiện lý do và cho gửi lại', async () => {
  const erasure = { id: 3, status: 'PENDING' as const, reason: null, requestedAt: '2026-12-20T03:00:00Z', decidedAt: null, note: null }
  await render({ ...FRESH, erasure })
  expect(text()).toContain('Đang chờ quản lý KTX duyệt')
  expect(button('Yêu cầu xóa dữ liệu')).toBeUndefined()
  await act(async () => root.render(null))
  await render({ ...FRESH, erasure: { ...erasure, status: 'REJECTED', decidedAt: '2026-12-21T03:00:00Z', note: 'Còn khiếu nại đang mở' } })
  expect(text()).toContain('Yêu cầu xóa dữ liệu bị từ chối')
  expect(text()).toContain('Còn khiếu nại đang mở')
  expect(button('Yêu cầu xóa dữ liệu')!.disabled).toBe(false)
})
