// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { StaffLayout, visibleGroups } from './StaffLayout'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../auth/AuthContext', () => ({
  useAuth: () => ({ user: { email: 'manager@fpt.edu.vn', roles }, logout: vi.fn(), logoutAll: vi.fn() }),
}))
vi.mock('../components/DemoClockBar', () => ({ DemoClockBar: () => null }))

let narrow: boolean
let roles: string[] = ['DORM_MANAGER']
let root: Root
beforeEach(() => {
  narrow = false
  roles = ['DORM_MANAGER']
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

const items = () => Array.from(nav().querySelectorAll('li.ant-menu-item')).map((li) => li.textContent)
const groupTitles = () => Array.from(nav().querySelectorAll('.ant-menu-item-group-title')).map((g) => g.textContent)

test('menu chia nhóm, đúng thứ tự, giữ tên mục', async () => {
  roles = ['SUPER_ADMIN', 'DORM_MANAGER']
  await render()
  expect(groupTitles()).toEqual(['Vận hành', 'Phòng và kỳ', 'Tiền', 'Hệ thống'])
  expect(items()).toEqual([
    'Tổng quan',
    'Quầy KTX', 'Việc cần làm', 'Sửa chữa', 'Nhân viên và lịch trực', 'Kiểm tra phòng', 'Đổi phòng', 'Buộc rời', 'Bảng tin', 'Ngày gia đình', 'Sinh viên', 'Yêu cầu xóa dữ liệu',
    'Tòa nhà', 'Loại phòng', 'Phòng', 'Tài sản phòng', 'Kỳ học',
    'Thanh toán', 'Công nợ', 'Dự báo kỳ tới', 'Chỉ số điện nước', 'Chốt điện nước',
    'Câu hỏi khảo sát', 'Danh mục tài sản', 'Cấu hình', 'Nhật ký kiểm toán', 'Tài khoản',
  ])
})

test('kế toán không thấy mục ngoài quyền, nhóm vẫn còn mục thì giữ', async () => {
  roles = ['ACCOUNTANT']
  await render()
  expect(items()).not.toContain('Việc cần làm')
  expect(items()).not.toContain('Sửa chữa')
  expect(items()).not.toContain('Kiểm tra phòng')
  expect(items()).not.toContain('Tài khoản')
  expect(groupTitles()).toContain('Vận hành')
})

test('Đổi phòng chỉ dành cho quản lý KTX', async () => {
  roles = ['DORM_STAFF']
  await render()
  expect(items()).toContain('Sửa chữa')
  expect(items()).not.toContain('Đổi phòng')
})

test('nhóm không còn mục nào thì bỏ cả tiêu đề', () => {
  const groups = visibleGroups([], [{ label: 'Rỗng', items: [{ key: '/x', label: 'X', roles: ['SUPER_ADMIN'] }] }])
  expect(groups).toEqual([])
})

test('màn hẹp: Esc đóng menu thì focus về nút menu', async () => {
  narrow = true
  await render()
  await act(async () => menuButton()!.click())
  const drawer = nav().closest('.ant-drawer') as HTMLElement
  await act(async () => drawer.querySelector<HTMLElement>('.ant-drawer-section, .ant-drawer-content')!.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true })))
  await vi.waitFor(() => expect(document.activeElement).toBe(menuButton()))
})

test('chỉ quản lý KTX thấy Bảng tin', () => {
  const sees = (r: string) => visibleGroups([r] as Parameters<typeof visibleGroups>[0]).some((g) => g.items.some((i) => i.key === '/announcements'))
  expect(['DORM_MANAGER', 'DORM_STAFF', 'ACCOUNTANT', 'SUPER_ADMIN'].map(sees)).toEqual([true, false, false, false])
})

test('quản lý và nhân viên KTX thấy Buộc rời', () => {
  const sees = (r: string) => visibleGroups([r] as Parameters<typeof visibleGroups>[0]).some((g) => g.items.some((i) => i.key === '/terminations'))
  expect(['DORM_MANAGER', 'DORM_STAFF', 'ACCOUNTANT', 'SUPER_ADMIN'].map(sees)).toEqual([true, true, false, false])
})

test('chỉ quản lý KTX thấy Yêu cầu xóa dữ liệu, và mục đó được chọn khi ở trang đó', async () => {
  const sees = (r: string) => visibleGroups([r] as Parameters<typeof visibleGroups>[0]).some((g) => g.items.some((i) => i.key === '/students/erasure-requests'))
  expect(['DORM_MANAGER', 'DORM_STAFF', 'ACCOUNTANT', 'SUPER_ADMIN'].map(sees)).toEqual([true, false, false, false])
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient()}>
      <MemoryRouter initialEntries={['/students/erasure-requests']}><App><StaffLayout /></App></MemoryRouter>
    </QueryClientProvider>))
  expect(nav().querySelector('li.ant-menu-item-selected')?.textContent).toBe('Yêu cầu xóa dữ liệu')
})

test('chỉ quản lý KTX thấy Ngày gia đình', () => {
  const sees = (r: string) => visibleGroups([r] as Parameters<typeof visibleGroups>[0]).some((g) => g.items.some((i) => i.key === '/family-days'))
  expect(['DORM_MANAGER', 'DORM_STAFF', 'ACCOUNTANT', 'SUPER_ADMIN'].map(sees)).toEqual([true, false, false, false])
})

test('nhân viên và lịch trực: ai giữ phiếu sửa chữa đều xem được, kế toán thì không', async () => {
  const sees = (r: string) => visibleGroups([r] as Parameters<typeof visibleGroups>[0]).some((g) => g.items.some((i) => i.key === '/staffing'))
  expect(['DORM_STAFF', 'DORM_MANAGER', 'SUPER_ADMIN'].every(sees)).toBe(true)
  expect(sees('ACCOUNTANT')).toBe(false)
})
