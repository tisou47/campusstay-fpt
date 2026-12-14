// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api } from '../../api/client'
import { StudentHomePage } from './StudentHomePage'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))
vi.mock('../../auth/AuthContext', () => ({ useAuth: () => ({ user: { roles: ['STUDENT'] } }) }))

const DATA: Record<string, unknown> = {
  '/me/profile': { fullName: 'Lê Thị Quỳnh', studentCode: 'IA170012' },
  '/me/credit': { score: 100, start: 100, minToRegister: 50, violations: [] },
  '/me/survey': { questions: [], answers: null, updatedAt: null, missing: [] },
  '/me/registration': {
    now: '2026-11-06T01:00:00Z', term: { id: 2, name: 'Spring2027' }, phase: 'REGISTRATION', phaseClosesAt: '2026-12-20T10:00:00Z',
    nextOpensAt: null, eligible: true, renewal: null, roomTypes: [], surveyDone: false, creditScore: 100, creditMinToRegister: 50,
    current: { id: 1, status: 'PENDING_PAYMENT', holdExpiresAt: '2026-11-06T03:00:00Z' },
  },
  '/me/invoices': [],
  '/me/stays': [],
}

let root: Root
beforeEach(() => {
  const media = { matches: false, addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {} }
  vi.stubGlobal('matchMedia', () => media)
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
})

async function render(failing: string[] = []) {
  vi.mocked(api).mockImplementation(async (path: string) => {
    if (failing.includes(path)) throw new Error('500')
    return DATA[path]
  })
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}><App>
      <MemoryRouter initialEntries={['/student']}>
        <Routes>
          <Route path="/student" element={<StudentHomePage />} />
          <Route path="/student/registration" element={<p id="page">registration</p>} />
        </Routes>
      </MemoryRouter>
    </App></QueryClientProvider>))
}
const text = () => document.body.textContent ?? ''
const button = (t: string) => Array.from(document.querySelectorAll('button')).find((b) => b.textContent?.replace(/\s/g, '') === t.replace(/\s/g, ''))

test('khảo sát tải lỗi: báo lỗi và có Thử lại, không báo "chưa làm khảo sát"', async () => {
  await render(['/me/survey'])
  await vi.waitFor(() => expect(text()).toContain('Không tải được khảo sát'))
  expect(text()).not.toContain('Bạn chưa làm khảo sát')
  expect(button('Thử lại')).toBeDefined()
})

test('hồ sơ tải lỗi: không hiện "Xin chào, " trống tên', async () => {
  await render(['/me/profile'])
  await vi.waitFor(() => expect(text()).toContain('Không tải được hồ sơ'))
  expect(text()).not.toContain('Xin chào,')
  expect(document.querySelector('h1')?.textContent).toBe('Trang chủ')
})

test('việc tiếp theo hiện tiêu đề và nút dẫn tới màn', async () => {
  await render()
  await vi.waitFor(() => expect(text()).toContain('Thanh toán trước'))
  expect(text()).toContain('Xin chào, Lê Thị Quỳnh')
  await act(async () => button('Thanh toán')!.click())
  expect(document.getElementById('page')?.textContent).toBe('registration')
})

test('việc tiếp theo tải lỗi: Thử lại, không nói "không có việc gì"', async () => {
  await render(['/me/registration'])
  await vi.waitFor(() => expect(text()).toContain('Không tải được việc tiếp theo'))
  expect(text()).not.toContain('không có việc gì')
})

test('thông tin ở tải lỗi: Thử lại, không đoán việc tiếp theo', async () => {
  await render(['/me/stays'])
  await vi.waitFor(() => expect(text()).toContain('Không tải được việc tiếp theo'))
  expect(text()).not.toContain('Thanh toán trước')
})
