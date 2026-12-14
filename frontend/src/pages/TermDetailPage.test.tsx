// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api } from '../api/client'
import type { Term } from '../api/types'
import { PricesTab } from './TermDetailPage'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))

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

test('xóa trắng ô giá rồi lưu thì gửi price null cho loại phòng đó', async () => {
  vi.mocked(api).mockImplementation(async (path: string) => {
    if (path === '/admin/terms/5/prices') {
      return [
        { roomTypeId: 1, roomTypeCode: 'R4', roomTypeName: 'Phòng 4', roomTypeActive: true, price: 1500000 },
        { roomTypeId: 2, roomTypeCode: 'R6', roomTypeName: 'Phòng 6', roomTypeActive: true, price: 1200000 },
      ]
    }
    return []
  })
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { staleTime: Infinity } } })}><App><PricesTab term={{ id: 5 } as Term} canEdit /></App></QueryClientProvider>))
  await vi.waitFor(() => expect(document.querySelectorAll('input.ant-input-number-input').length).toBe(2))

  const input = document.querySelectorAll<HTMLInputElement>('input.ant-input-number-input')[0]
  await vi.waitFor(() => expect(input.value).toBe('1.500.000'))
  const setValue = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')!.set!
  await act(async () => {
    input.focus()
    setValue.call(input, '')
    input.dispatchEvent(new Event('input', { bubbles: true }))
    input.blur()
  })
  await vi.waitFor(() => expect(input.value).toBe(''))
  const save = Array.from(document.querySelectorAll('button')).find((b) => b.textContent?.replace(/\s/g, '') === 'Lưugiá')!
  await act(async () => save.click())

  const put = vi.mocked(api).mock.calls.find(([, init]) => init?.method === 'PUT')
  expect(put).toBeDefined()
  expect(JSON.parse(put![1]!.body as string)).toEqual([{ roomTypeId: 1, price: null }])
})
