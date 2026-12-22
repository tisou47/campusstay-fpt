// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api, ApiErrorResponse } from '../api/client'
import type { Student } from '../api/types'
import { useAuth } from '../auth/AuthContext'
import { StudentDetailPage } from './StudentDetailPage'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))
vi.mock('../auth/AuthContext', () => ({ useAuth: vi.fn() }))

const student: Student = {
  id: 5, studentCode: 'SE180123', email: 'an@fpt.edu.vn', fullName: 'Nguyễn An', gender: 'MALE', cohort: 'K18',
  major: 'SE', academicStatus: 'ACTIVE', surveyDone: false, lifestyle: null, lifestyleUpdatedAt: null, importedAt: null, erased: false,
}

let root: Root
let deleted: boolean
beforeEach(() => {
  deleted = false
  const media = { matches: false, addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {} }
  vi.stubGlobal('matchMedia', () => media)
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  vi.mocked(useAuth).mockReturnValue({ user: { roles: ['SUPER_ADMIN'] } } as unknown as ReturnType<typeof useAuth>)
  vi.mocked(api).mockImplementation(async (path: string, init?: RequestInit) => {
    if (init?.method === 'DELETE') {
      deleted = true
      return undefined
    }
    if (path === '/admin/students/5') {
      if (deleted) throw new ApiErrorResponse(404, 'NOT_FOUND', 'Không tìm thấy', null)
      return student
    }
    return []
  })
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
})

const button = (text: string) =>
  Array.from(document.querySelectorAll<HTMLButtonElement>('button')).filter((b) => b.textContent?.replace(/\s/g, '') === text).pop()!

test('xóa sinh viên từ trang chi tiết thì về danh sách (dòng 13)', async () => {
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter initialEntries={['/students/5']}>
        <App>
          <Routes>
            <Route path="/students/:id" element={<StudentDetailPage />} />
            <Route path="/students" element={<p id="list">danh sách</p>} />
          </Routes>
        </App>
      </MemoryRouter>
    </QueryClientProvider>))
  await vi.waitFor(() => expect(document.body.textContent).toContain('Nguyễn An'))
  await act(async () => button('Sửa').click())
  await vi.waitFor(() => expect(button('Xóa')).toBeTruthy())
  await act(async () => button('Xóa').click())
  const ok = await vi.waitFor(() => document.querySelector<HTMLButtonElement>('.ant-popconfirm .ant-btn-primary')!)
  await act(async () => ok.click())
  await vi.waitFor(() => expect(document.getElementById('list')).not.toBeNull())
  expect(vi.mocked(api)).toHaveBeenCalledWith('/admin/students/5', { method: 'DELETE' })
  expect(document.body.textContent).not.toContain('Không tải được')
  // No refetch of the deleted student before leaving, so the 404 never reaches the screen, even for a moment.
  expect(vi.mocked(api).mock.calls.filter(([path, init]) => path === '/admin/students/5' && !init)).toHaveLength(1)
})

test('sinh viên đã xóa dữ liệu: nhãn ở đầu trang, không có nút Sửa', async () => {
  vi.mocked(api).mockImplementation(async (path: string) =>
    path === '/admin/students/5' ? { ...student, fullName: 'Sinh viên đã xóa dữ liệu', erased: true } : [])
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter initialEntries={['/students/5']}>
        <App><Routes><Route path="/students/:id" element={<StudentDetailPage />} /></Routes></App>
      </MemoryRouter>
    </QueryClientProvider>))
  await vi.waitFor(() => expect(document.body.textContent).toContain('Sinh viên đã xóa dữ liệu'))
  expect([...document.querySelectorAll('.ant-tag')].map((t) => t.textContent)).toContain('Đã xóa dữ liệu')
  expect(Array.from(document.querySelectorAll('button')).some((b) => b.textContent?.replace(/\s/g, '') === 'Sửa')).toBe(false)
})
