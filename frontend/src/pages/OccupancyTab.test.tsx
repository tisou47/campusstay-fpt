// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api } from '../api/client'
import { useAuth } from '../auth/AuthContext'
import { colors } from '../theme'
import { OccupancyTab } from './OccupancyTab'

vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))
vi.mock('../auth/AuthContext', () => ({ useAuth: vi.fn() }))

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true

let root: Root
beforeEach(() => {
  vi.stubGlobal('matchMedia', (q: string) => ({ matches: q.includes('min-width'), media: q, addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {} }))
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  vi.mocked(useAuth).mockReturnValue({ user: { roles: ['DORM_STAFF'] } } as unknown as ReturnType<typeof useAuth>)
  vi.mocked(api).mockResolvedValue([
    { id: 1, studentCode: 'SE1', fullName: 'A', buildingCode: 'A', roomNumber: '101', bedLabel: 'B1', roomTypeName: 'R4', status: 'CANCELLED' },
  ])
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
})

const hex = (rgb: string) => '#' + rgb.match(/\d+/g)!.map((n) => Number(n).toString(16).padStart(2, '0')).join('').toUpperCase()

test('đơn đã hủy cùng màu xám như ở Quầy KTX (review PR 2)', async () => {
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient()}>
      <App><OccupancyTab termId={2} /></App>
    </QueryClientProvider>))
  const tag = await vi.waitFor(() => {
    const t = Array.from(document.querySelectorAll<HTMLElement>('.ant-tag')).find((x) => x.textContent === 'Đã hủy')
    if (!t) throw new Error('chưa có nhãn')
    return t
  })
  expect(hex(tag.style.color)).toBe(colors.neutral.toUpperCase())
})
