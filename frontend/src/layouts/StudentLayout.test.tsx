// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api } from '../api/client'
import { StudentLayout } from './StudentLayout'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../auth/AuthContext', () => ({ useAuth: () => ({ logout: vi.fn() }) }))
vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))
vi.mock('../components/DemoClockBar', () => ({ DemoClockBar: () => null }))

let wide: boolean
let root: Root
beforeEach(() => {
  wide = false
  vi.mocked(api).mockResolvedValue([])
  // antd's breakpoints ask "(min-width: …)": a wide screen answers yes to every one, a phone to none.
  vi.stubGlobal('matchMedia', (q: string) => ({
    matches: wide && q.includes('min-width'), addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {},
  }))
  // Current browsers return a Promise here; an effect that returns it crashes the whole page.
  vi.stubGlobal('scrollTo', vi.fn(() => Promise.resolve()))
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
})

const LABELS = ['Trang chủ', 'Đăng ký phòng', 'Phòng của tôi', 'Hóa đơn', 'Hồ sơ', 'Khảo sát']
const render = () => act(async () => root.render(
  <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}><App>
    <MemoryRouter initialEntries={['/student/invoices']}>
      <Routes>
        <Route element={<StudentLayout />}>
          <Route path="/student/invoices" element={<p id="page">invoices</p>} />
          <Route path="/student/notifications" element={<p id="page">notifications</p>} />
          <Route path="/student/survey" element={<p id="page">survey</p>} />
        </Route>
      </Routes>
    </MemoryRouter>
  </App></QueryClientProvider>))
const bottomNav = () => document.querySelector('nav.cs-bottom-nav[aria-label="Menu chính"]') as HTMLElement | null

test('điện thoại: thanh dưới có đủ 6 mục, mục đang mở có aria-current', async () => {
  await render()
  const items = Array.from(bottomNav()!.querySelectorAll('button'))
  expect(items.map((b) => b.textContent)).toEqual(LABELS)
  expect(items.find((b) => b.getAttribute('aria-current') === 'page')?.textContent).toBe('Hóa đơn')
  expect(document.querySelector('.ant-menu-horizontal')).toBeNull()
})

test('màn rộng: menu ngang, không có thanh dưới', async () => {
  wide = true
  await render()
  expect(document.querySelector('.ant-menu-horizontal')).not.toBeNull()
  expect(bottomNav()).toBeNull()
})

test('bấm một mục thì chuyển trang', async () => {
  await render()
  const survey = Array.from(bottomNav()!.querySelectorAll('button')).find((b) => b.textContent === 'Khảo sát')!
  await act(async () => survey.click())
  expect(document.getElementById('page')?.textContent).toBe('survey')
})

test('đổi màn thì về đầu trang', async () => {
  await render()
  vi.mocked(window.scrollTo).mockClear()
  await act(async () => (bottomNav()!.lastElementChild as HTMLElement).click())
  expect(window.scrollTo).toHaveBeenCalledWith(0, 0)
})

const bell = () => document.querySelector('button[aria-label^="Thông báo"]') as HTMLButtonElement
test('chuông cộng tin và thông báo chưa đọc, bấm thì mở trang Thông báo', async () => {
  vi.mocked(api).mockImplementation((async (p: string) =>
    p === '/me/announcements' ? [{ id: 1, read: false }, { id: 2, read: false }, { id: 3, read: true }] : [{ id: 1, read: false }]) as typeof api)
  await render()
  await vi.waitFor(() => expect(bell().getAttribute('aria-label')).toBe('Thông báo, 3 chưa đọc'))
  await act(async () => bell().click())
  expect(document.getElementById('page')?.textContent).toBe('notifications')
  expect(bottomNav()!.querySelectorAll('button')).toHaveLength(6)
})

test('không có gì chưa đọc hoặc không tải được thì chuông không có số', async () => {
  await render()
  expect(bell().getAttribute('aria-label')).toBe('Thông báo')
  vi.mocked(api).mockRejectedValue(new Error('mất mạng'))
  await render()
  expect(bell().getAttribute('aria-label')).toBe('Thông báo')
})
