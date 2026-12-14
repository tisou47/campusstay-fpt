// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api, ApiErrorResponse } from '../api/client'
import type { Setting } from '../api/types'
import { useAuth } from '../auth/AuthContext'
import { SETTING_LABELS } from '../lib/settingLabels'
import { SettingsPage } from './SettingsPage'

vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))
vi.mock('../auth/AuthContext', () => ({ useAuth: vi.fn() }))

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true

const PROBLEM = 'Giá trị phải từ 1 đến 72'
const setting: Setting = {
  key: 'HOLD_HOURS', type: 'INTEGER', group: 'REGISTRATION', value: 24, min: 1, max: 72, description: 'Giữ chỗ chờ thanh toán.', updatedAt: null,
}

let root: Root
beforeEach(() => {
  vi.stubGlobal('matchMedia', (q: string) => ({ matches: q.includes('min-width'), media: q, addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {} }))
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  vi.mocked(useAuth).mockReturnValue({ user: { roles: ['DORM_MANAGER'] } } as unknown as ReturnType<typeof useAuth>)
  vi.mocked(api).mockImplementation(async (_path: string, init?: RequestInit) => {
    if (init?.method === 'PUT') throw new ApiErrorResponse(422, 'INVALID_SETTINGS', 'Cấu hình không hợp lệ', { HOLD_HOURS: PROBLEM })
    return [setting]
  })
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
})

test('lỗi cấu hình hiện nhãn, không hiện tên khóa gốc (dòng 6)', async () => {
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <App><SettingsPage /></App>
    </QueryClientProvider>))
  await vi.waitFor(() => expect(document.body.textContent).toContain(SETTING_LABELS.HOLD_HOURS))
  const save = Array.from(document.querySelectorAll('button')).find((b) => b.textContent?.includes('Lưu cấu hình'))!
  await act(async () => save.click())
  await vi.waitFor(() => expect(document.body.textContent).toContain(PROBLEM))
  expect(document.body.textContent).not.toContain('HOLD_HOURS')
  const item = Array.from(document.querySelectorAll('.ant-form-item')).find((i) => i.textContent?.includes(SETTING_LABELS.HOLD_HOURS))!
  expect(item.textContent).toContain(PROBLEM)
})
