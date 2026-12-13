// @vitest-environment jsdom
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { ApiErrorResponse } from '../api/client'
import { useAuth } from '../auth/AuthContext'
import { ChangePasswordPage } from './ChangePasswordPage'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../auth/AuthContext', () => ({ useAuth: vi.fn() }))

const changePassword = vi.fn()
let root: Root
beforeEach(() => {
  const media = { matches: false, addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {} }
  vi.stubGlobal('matchMedia', () => media)
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  changePassword.mockReset().mockResolvedValue(undefined)
  vi.mocked(useAuth).mockReturnValue({
    user: { id: 1, email: 'quay@fpt.edu.vn', roles: ['DORM_STAFF'], passwordChangeRequired: true },
    changePassword,
  } as unknown as ReturnType<typeof useAuth>)
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
})

async function render() {
  await act(async () => root.render(
    <App>
      <MemoryRouter initialEntries={['/change-password']}>
        <Routes>
          <Route path="/change-password" element={<ChangePasswordPage />} />
          <Route path="/" element={<div>TRANG CHỦ</div>} />
        </Routes>
      </MemoryRouter>
    </App>))
}

// React tracks the value itself, so set it through the native setter and fire input.
function type(id: string, value: string) {
  const input = document.getElementById(id) as HTMLInputElement
  Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')!.set!.call(input, value)
  input.dispatchEvent(new Event('input', { bubbles: true }))
}

async function fillAndSubmit(current: string, next: string, again: string) {
  await act(async () => {
    type('current', current)
    type('next', next)
    type('again', again)
  })
  await act(async () => document.querySelector<HTMLButtonElement>('button[type="submit"]')!.click())
}

test('chặn mật khẩu dưới 10 ký tự trước khi gửi', async () => {
  await render()
  await fillAndSubmit('TamThoi2345', 'ngan123', 'ngan123')
  await vi.waitFor(() => expect(document.body.textContent).toContain('ít nhất 10 ký tự'))
  expect(changePassword).not.toHaveBeenCalled()
})

test('chặn khi hai ô mật khẩu mới không khớp', async () => {
  await render()
  await fillAndSubmit('TamThoi2345', 'Matkhau@2026', 'Matkhau@2027')
  await vi.waitFor(() => expect(document.body.textContent).toContain('không khớp'))
  expect(changePassword).not.toHaveBeenCalled()
})

test('gửi current/new và về trang chủ khi thành công', async () => {
  await render()
  await fillAndSubmit('TamThoi2345', 'Matkhau@2026', 'Matkhau@2026')
  await vi.waitFor(() => expect(document.body.textContent).toContain('TRANG CHỦ'))
  expect(changePassword).toHaveBeenCalledWith('TamThoi2345', 'Matkhau@2026')
})

test('hiện thông báo của máy chủ khi WEAK_PASSWORD', async () => {
  changePassword.mockRejectedValue(new ApiErrorResponse(422, 'WEAK_PASSWORD', 'Mật khẩu mới không được trùng email', null))
  await render()
  await fillAndSubmit('TamThoi2345', 'quay@fpt.edu.vn', 'quay@fpt.edu.vn')
  await vi.waitFor(() => expect(document.body.textContent).toContain('Mật khẩu mới không được trùng email'))
  expect(document.body.textContent).not.toContain('TRANG CHỦ')
})
