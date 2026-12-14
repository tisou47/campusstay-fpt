// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api, ApiErrorResponse } from '../api/client'
import { DebtsPage } from './DebtsPage'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))

let root: Root
beforeEach(() => {
  const media = { matches: false, addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {} }
  vi.stubGlobal('matchMedia', () => media)
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  vi.mocked(api).mockImplementation(async (path: string) => {
    if (path.startsWith('/dashboard/debts')) throw new ApiErrorResponse(500, 'INTERNAL_ERROR', 'Đã có lỗi xảy ra', null)
    return []
  })
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
})

test('tải công nợ lỗi thì báo lỗi, không hiện 0 ₫ hay bảng trống', async () => {
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter><App><DebtsPage /></App></MemoryRouter>
    </QueryClientProvider>))
  await vi.waitFor(() => expect(document.body.textContent).toContain('Không tải được'))
  expect(document.body.textContent).not.toMatch(/(?<![\d.])0\s₫/)
  expect(Array.from(document.querySelectorAll('button')).some((b) => b.textContent?.replace(/\s/g, '') === 'Thửlại')).toBe(true)
  expect(document.querySelector('.ant-empty')).toBeNull()
})
