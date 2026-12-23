// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api } from '../api/client'
import type { StaffTask } from '../api/types'
import { useAuth } from '../auth/AuthContext'
import { TasksPage } from './TasksPage'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))
vi.mock('../auth/AuthContext', () => ({ useAuth: vi.fn() }))

const dispute: StaffTask = {
  id: 1, type: 'DISPUTE', roomId: 3, roomLabel: 'DOM_A-101', buildingId: 1, buildingCode: 'DOM_A', bookingId: 9,
  studentCode: 'MC170004', fullName: 'Lê Cường', dueAt: '2026-12-20T03:00:00Z', overdue: false, status: 'OPEN',
  inspectedAt: null, doorCodeChangedAt: null, doneAt: null, doneBy: null,
}

let root: Root
beforeEach(() => {
  const media = { matches: false, addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {} }
  vi.stubGlobal('matchMedia', () => media)
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  vi.mocked(api).mockImplementation(async (path: string) => (path.startsWith('/admin/tasks') ? [dispute] : []))
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
})

const render = async (role: string) => {
  vi.mocked(useAuth).mockReturnValue({ user: { roles: [role] } } as unknown as ReturnType<typeof useAuth>)
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient()}><MemoryRouter><App><TasksPage /></App></MemoryRouter></QueryClientProvider>))
  await vi.waitFor(() => expect(document.body.textContent).toContain('MC170004'))
}

test('nhân viên quầy thấy việc khiếu nại ghi Chờ quản lý (dòng 72)', async () => {
  await render('DORM_STAFF')
  expect(document.body.textContent).toContain('Chờ quản lý')
})

test('quản lý tự quyết khiếu nại nên không có nhãn Chờ quản lý', async () => {
  await render('DORM_MANAGER')
  expect(document.body.textContent).not.toContain('Chờ quản lý')
})

const taskCalls = () => vi.mocked(api).mock.calls.map(([p]) => String(p)).filter((p) => p.startsWith('/admin/tasks'))

test('someone with buildings sees their buildings\' tasks first, and may choose every building', async () => {
  vi.mocked(api).mockImplementation(async (path: string) => {
    if (path === '/admin/staffing/me') return { buildings: [{ id: 1, code: 'DOM_A' }] }
    return path.startsWith('/admin/tasks') ? [dispute] : []
  })
  await render('DORM_STAFF')
  expect(taskCalls().every((p) => p.includes('myBuildings=true'))).toBe(true)
  expect(document.body.textContent).toContain('Tòa của tôi')
})

test('nobody\'s buildings: every building, no "Tòa của tôi"', async () => {
  vi.mocked(api).mockImplementation(async (path: string) => {
    if (path === '/admin/staffing/me') return { buildings: [] }
    return path.startsWith('/admin/tasks') ? [dispute] : []
  })
  await render('DORM_STAFF')
  expect(taskCalls().some((p) => p.includes('myBuildings'))).toBe(false)
  expect(document.body.textContent).not.toContain('Tòa của tôi')
})
