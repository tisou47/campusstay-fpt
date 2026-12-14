// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api, ApiErrorResponse } from '../api/client'
import { AuditLogPage } from './AuditLogPage'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))

const fail = () => { throw new ApiErrorResponse(500, 'INTERNAL_ERROR', 'Đã có lỗi xảy ra', null) }
let check: () => unknown
let log: () => unknown

let root: Root
beforeEach(() => {
  check = () => undefined // 204: no check ran yet
  log = () => ({ items: [], total: 0, page: 0, size: 50 })
  const media = { matches: false, addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {} }
  vi.stubGlobal('matchMedia', () => media)
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  vi.mocked(api).mockImplementation(async (path: string) => (path === '/admin/audit-log/check' ? check() : log()))
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
})

const render = () => act(async () => root.render(
  <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
    <MemoryRouter><App><AuditLogPage /></App></MemoryRouter>
  </QueryClientProvider>))
const hasButton = (text: string) =>
  Array.from(document.querySelectorAll('button')).some((b) => b.textContent?.replace(/\s/g, '') === text.replace(/\s/g, ''))

test('API trả 204 thì ghi Chưa kiểm tra lần nào', async () => {
  await render()
  await vi.waitFor(() => expect(document.body.textContent).toContain('Chưa kiểm tra lần nào'))
})

test('API lỗi thì báo không tải được kết quả kiểm tra, có Thử lại, vẫn kiểm tra được', async () => {
  check = fail
  await render()
  await vi.waitFor(() => expect(document.body.textContent).toContain('Không tải được kết quả kiểm tra'))
  expect(document.body.textContent).not.toContain('Chưa kiểm tra lần nào')
  expect(hasButton('Thử lại')).toBe(true)
  expect(hasButton('Kiểm tra toàn vẹn')).toBe(true)
})

test('tải nhật ký lỗi thì báo lỗi, không hiện bảng trống', async () => {
  log = fail
  await render()
  await vi.waitFor(() => expect(document.body.textContent).toContain('Không tải được nhật ký'))
  expect(document.querySelector('.ant-empty')).toBeNull()
})

test('nhật ký trống thì nói rõ vì sao, không dùng câu mặc định', async () => {
  await render()
  await vi.waitFor(() => expect(document.body.textContent).toContain('Không có dòng nhật ký nào khớp bộ lọc.'))
})

test('đang tải lần đầu thì hiện khung xám, không hiện bảng trống', async () => {
  log = () => new Promise(() => {})
  check = () => new Promise(() => {})
  await render()
  expect(document.querySelectorAll('.ant-skeleton').length).toBeGreaterThanOrEqual(2) // dải kiểm tra + bảng
  expect(document.querySelector('.ant-table')).toBeNull()
})
