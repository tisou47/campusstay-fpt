// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api } from '../api/client'
import type { Student } from '../api/types'
import { useAuth } from '../auth/AuthContext'
import { StudentsPage } from './StudentsPage'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))
vi.mock('../auth/AuthContext', () => ({ useAuth: vi.fn() }))

const LONG = 'Nguyễn Thị Phương Thảo Nguyễn Thị Phương Thảo Nguyễn Thị Phương'
const student: Student = {
  id: 5, studentCode: 'SE180123', email: 'thaontpse180123@fpt.edu.vn', fullName: LONG, gender: 'FEMALE', cohort: 'K18',
  major: 'SE', academicStatus: 'ACTIVE', surveyDone: true, lifestyle: null, lifestyleUpdatedAt: null, importedAt: null, erased: false,
}

let root: Root
beforeEach(() => {
  // A 1366px laptop: every antd "(min-width: …)" breakpoint matches.
  vi.stubGlobal('matchMedia', (q: string) => ({
    matches: q.includes('min-width'), addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {},
  }))
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  vi.mocked(useAuth).mockReturnValue({ user: { roles: ['DORM_MANAGER'] } } as unknown as ReturnType<typeof useAuth>)
  vi.mocked(api).mockImplementation(async () => ({ items: [student], total: 1, page: 0, size: 50 }))
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
})

test('bảng sinh viên gọn: đúng cột, họ tên và email cắt bằng dấu ba chấm (dòng 15)', async () => {
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient()}><MemoryRouter><App><StudentsPage /></App></MemoryRouter></QueryClientProvider>))
  await vi.waitFor(() => expect(document.body.textContent).toContain('SE180123'))
  expect(Array.from(document.querySelectorAll('thead th')).map((th) => th.textContent))
    .toEqual(['MSSV', 'Họ tên', 'Email', 'Giới tính', 'Khóa · Ngành', 'Trạng thái', 'Khảo sát', ''])
  const cells = Array.from(document.querySelectorAll('tbody tr.ant-table-row td'))
  expect(cells[1].classList).toContain('ant-table-cell-ellipsis')
  expect(cells[2].classList).toContain('ant-table-cell-ellipsis')
  expect(cells[4].textContent).toBe('K18 · SE')
})

test('sinh viên đã xóa dữ liệu: có nhãn, không có nút Sửa', async () => {
  vi.mocked(api).mockImplementation(async () => ({
    items: [student, { ...student, id: 6, studentCode: 'SE180124', fullName: 'Sinh viên đã xóa dữ liệu', erased: true }], total: 2, page: 0, size: 50,
  }))
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient()}><MemoryRouter><App><StudentsPage /></App></MemoryRouter></QueryClientProvider>))
  await vi.waitFor(() => expect(document.body.textContent).toContain('SE180124'))
  const row = (id: number) => document.querySelector(`tr[data-row-key='${id}']`)!
  expect(row(6).textContent).toContain('Đã xóa dữ liệu')
  expect(row(6).querySelector('button')).toBeNull()
  expect(row(5).querySelector('button')?.textContent?.replace(/\s/g, '')).toBe('Sửa')
})
