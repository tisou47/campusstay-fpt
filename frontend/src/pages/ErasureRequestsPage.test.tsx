// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api } from '../api/client'
import type { ErasureRequest } from '../api/types'
import { ErasureRequestsPage } from './ErasureRequestsPage'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))

const FREE: ErasureRequest = {
  id: 7, studentId: 5, studentCode: 'SE180123', fullName: 'Nguyễn An', reason: 'Em đã ra trường, không ở KTX nữa', status: 'PENDING',
  requestedAt: '2026-12-20T03:00:00Z', decidedAt: null, decidedBy: null, note: null, blockers: [],
}
const BLOCKED: ErasureRequest = {
  ...FREE, id: 8, studentId: 6, studentCode: 'SE180124', fullName: 'Trần Bình', reason: null,
  blockers: ['Còn hóa đơn chưa trả', 'Còn khoản hoàn chưa chuyển'],
}
const REJECTED: ErasureRequest = {
  ...FREE, id: 9, studentId: 7, studentCode: 'SE180125', fullName: 'Lê Chi', status: 'REJECTED', decidedAt: '2026-12-21T03:00:00Z',
  decidedBy: 'manager@fpt.edu.vn', note: 'Đang có khiếu nại chưa giải quyết',
}

let root: Root
beforeEach(() => {
  vi.stubGlobal('matchMedia', (q: string) => ({
    matches: q.includes('min-width'), addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {},
  }))
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  vi.mocked(api).mockImplementation(async (path: string, init?: RequestInit) => {
    if (init?.method === 'POST') return undefined
    if (path === '/admin/erasure-requests?status=PENDING') return [FREE, BLOCKED]
    if (path === '/admin/erasure-requests?status=DECIDED') return [REJECTED]
    return []
  })
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
})

// The same two routes as App.tsx: the fixed path must win over /students/:id.
const render = () => act(async () => root.render(
  <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
    <MemoryRouter initialEntries={['/students/erasure-requests']}>
      <App>
        <Routes>
          <Route path="/students/:id" element={<p>chi tiết sinh viên</p>} />
          <Route path="/students/erasure-requests" element={<ErasureRequestsPage />} />
        </Routes>
      </App>
    </MemoryRouter>
  </QueryClientProvider>))
const row = (id: number) => document.querySelector(`tr[data-row-key='${id}']`)!
const button = (text: string, scope: ParentNode = document) =>
  Array.from(scope.querySelectorAll<HTMLButtonElement>('button')).find((b) => b.textContent?.replace(/\s/g, '') === text.replace(/\s/g, ''))
const modal = () => document.querySelector<HTMLElement>('.ant-modal-wrap:not([style*="display: none"]) .ant-modal')!
const posts = (path: string) => vi.mocked(api).mock.calls.filter(([p, i]) => p === path && i?.method === 'POST').map(([, i]) => JSON.parse(i!.body as string))

test('đơn chờ trước, rồi đơn đã quyết định; đủ MSSV, họ tên, lý do', async () => {
  await render()
  await vi.waitFor(() => expect(row(7)?.textContent).toContain('SE180123'))
  expect(document.body.textContent).not.toContain('chi tiết sinh viên')
  expect(row(7).textContent).toContain('Nguyễn An')
  expect(row(7).textContent).toContain('Em đã ra trường, không ở KTX nữa')
  expect(row(9).textContent).toContain('Từ chối')
  expect(row(9).textContent).toContain('Đang có khiếu nại chưa giải quyết')
  const keys = [...document.querySelectorAll('tr[data-row-key]')].map((r) => r.getAttribute('data-row-key'))
  expect(keys.indexOf('8')).toBeLessThan(keys.indexOf('9'))
})

test('còn ràng buộc thì khóa nút Duyệt và ghi lý do', async () => {
  await render()
  await vi.waitFor(() => expect(row(8)).toBeTruthy())
  expect(row(8).textContent).toContain('Còn hóa đơn chưa trả')
  expect(row(8).textContent).toContain('Còn khoản hoàn chưa chuyển')
  expect(button('Duyệt', row(8))!.disabled).toBe(true)
  expect(button('Duyệt', row(7))!.disabled).toBe(false)
})

test('duyệt: hỏi lại với đủ MSSV, họ tên, lý do rồi mới gửi', async () => {
  await render()
  await vi.waitFor(() => expect(row(7)).toBeTruthy())
  await act(async () => button('Duyệt', row(7))!.click())
  await vi.waitFor(() => expect(modal()?.textContent).toContain('SE180123'))
  expect(modal().textContent).toContain('Nguyễn An')
  expect(modal().textContent).toContain('Em đã ra trường, không ở KTX nữa')
  expect(modal().textContent).toContain('không khôi phục được')
  expect(posts('/admin/erasure-requests/7/approve')).toEqual([])
  await act(async () => button('Duyệt và ẩn danh', modal())!.click())
  await vi.waitFor(() => expect(posts('/admin/erasure-requests/7/approve')).toEqual([{}]))
})

test('từ chối phải có lý do từ 10 ký tự', async () => {
  await render()
  await vi.waitFor(() => expect(row(8)).toBeTruthy())
  await act(async () => button('Từ chối', row(8))!.click())
  const note = await vi.waitFor(() => {
    const el = modal()?.querySelector<HTMLTextAreaElement>('textarea')
    expect(el).toBeTruthy()
    return el!
  })
  const type = (text: string) => act(async () => {
    Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype, 'value')!.set!.call(note, text)
    note.dispatchEvent(new Event('input', { bubbles: true }))
  })
  await type('Còn nợ')
  await act(async () => button('Từ chối', modal())!.click())
  await vi.waitFor(() => expect(modal().textContent).toContain('Ít nhất 10 ký tự'))
  await type('Còn hóa đơn chưa trả, hãy trả xong rồi gửi lại')
  await act(async () => button('Từ chối', modal())!.click())
  await vi.waitFor(() => expect(posts('/admin/erasure-requests/8/reject')).toEqual([{ note: 'Còn hóa đơn chưa trả, hãy trả xong rồi gửi lại' }]))
})
