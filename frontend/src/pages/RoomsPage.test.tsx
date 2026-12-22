// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api } from '../api/client'
import { useAuth } from '../auth/AuthContext'
import { RoomsPage } from './RoomsPage'

vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))
vi.mock('../auth/AuthContext', () => ({ useAuth: vi.fn() }))

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true

const room = (id: number) => ({ id, displayName: `A-${id}`, floor: 1, roomTypeCode: 'R4', gender: 'MALE', status: 'ACTIVE', beds: [] })

let root: Root
beforeEach(() => {
  vi.stubGlobal('matchMedia', (q: string) => ({ matches: q.includes('min-width'), media: q, addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {} }))
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  vi.mocked(useAuth).mockReturnValue({ user: { roles: ['DORM_MANAGER'] } } as unknown as ReturnType<typeof useAuth>)
  vi.mocked(api).mockImplementation(async (path: string) => {
    if (path.startsWith('/admin/rooms?page=0')) return { items: Array.from({ length: 50 }, (_, i) => room(i + 1)), total: 120 }
    if (path.startsWith('/admin/rooms?page=1')) return new Promise(() => {}) // page 2 still loading
    return []
  })
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
})

test('sang trang 2 thì bảng phòng vẫn hiện trong lúc tải (review PR 2)', async () => {
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient()}>
      <MemoryRouter><App><RoomsPage /></App></MemoryRouter>
    </QueryClientProvider>))
  await vi.waitFor(() => expect(document.body.textContent).toContain('A-50'))
  await act(async () => document.querySelector<HTMLElement>('.ant-pagination-item-2 a')!.click())
  await vi.waitFor(() => expect(vi.mocked(api).mock.calls.some(([p]) => String(p).startsWith('/admin/rooms?page=1'))).toBe(true))
  expect(document.querySelector('.ant-skeleton')).toBeNull()
  expect(document.body.textContent).toContain('A-50')
}, 15000)
