// @vitest-environment jsdom
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { useAuth, type User } from './AuthContext'
import { RequireAuth } from './RequireAuth'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('./AuthContext', () => ({ useAuth: vi.fn() }))

let root: Root
beforeEach(() => {
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  document.body.innerHTML = ''
})

async function renderAs(user: User) {
  vi.mocked(useAuth).mockReturnValue({ user, loading: false, unreachable: false } as ReturnType<typeof useAuth>)
  await act(async () => root.render(
    <MemoryRouter initialEntries={['/students']}>
      <Routes>
        <Route path="/students" element={<RequireAuth area="staff"><div>SINH VIÊN</div></RequireAuth>} />
        <Route path="/change-password" element={<div>ĐỔI MẬT KHẨU</div>} />
      </Routes>
    </MemoryRouter>))
}

test('đưa người phải đổi mật khẩu sang /change-password', async () => {
  await renderAs({ id: 1, email: 'a@fpt.edu.vn', roles: ['DORM_STAFF'], passwordChangeRequired: true })
  expect(document.body.textContent).toBe('ĐỔI MẬT KHẨU')
})

test('người đã đổi mật khẩu vào thẳng trang', async () => {
  await renderAs({ id: 1, email: 'a@fpt.edu.vn', roles: ['DORM_STAFF'], passwordChangeRequired: false })
  expect(document.body.textContent).toBe('SINH VIÊN')
})
