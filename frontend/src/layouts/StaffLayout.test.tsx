// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { StaffLayout } from './StaffLayout'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../auth/AuthContext', () => ({
  useAuth: () => ({ user: { email: 'manager@fpt.edu.vn', roles: ['DORM_MANAGER'] }, logout: vi.fn(), logoutAll: vi.fn() }),
}))
vi.mock('../components/DemoClockBar', () => ({ DemoClockBar: () => null }))

let narrow: boolean
let root: Root
beforeEach(() => {
  narrow = false
  vi.stubGlobal('matchMedia', () => ({ matches: narrow, addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {} }))
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
})

const render = () => act(async () => root.render(
  <QueryClientProvider client={new QueryClient()}>
    <MemoryRouter><App><StaffLayout /></App></MemoryRouter>
  </QueryClientProvider>))
const nav = () => document.querySelector('nav[aria-label="Menu chính"]') as HTMLElement
const menuButton = () => document.querySelector('button[aria-controls="menu-chinh"]') as HTMLButtonElement | null

test('màn hẹp: không có mục menu ẩn nhận Tab, nút thật mở menu trong ngăn kéo, chọn mục thì đóng', async () => {
  narrow = true
  await render()
  expect(nav()).toBeNull() // khung bên trống, không còn mục nào bị cắt mà vẫn nhận Tab
  const button = menuButton()!
  expect(button.getAttribute('aria-label')).toBe('Mở menu')
  expect(button.getAttribute('aria-expanded')).toBe('false')

  await act(async () => button.click())
  expect(nav()?.closest('.ant-drawer')).toBeTruthy()
  expect(menuButton()!.getAttribute('aria-expanded')).toBe('true')

  await act(async () => (Array.from(nav().querySelectorAll('li')).find((li) => li.textContent === 'Công nợ') as HTMLElement).click())
  expect(menuButton()!.getAttribute('aria-expanded')).toBe('false')
})

test('màn rộng: menu luôn mở, không có nút gập', async () => {
  await render()
  expect(nav()).toBeTruthy()
  expect(nav().closest('.ant-drawer')).toBeNull()
  expect(menuButton()).toBeNull()
})

test('menu tài khoản mở được bằng Enter (bấm), không chỉ rê chuột', async () => {
  await render()
  const account = Array.from(document.querySelectorAll('button')).find((b) => b.textContent === 'manager@fpt.edu.vn')!
  await act(async () => account.click())
  await vi.waitFor(() => expect(document.body.textContent).toContain('Đổi mật khẩu'))
})
