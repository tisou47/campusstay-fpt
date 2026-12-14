// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api } from '../api/client'
import type { Room } from '../api/types'
import { RoomFormModal } from './RoomFormModal'

vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true

let root: Root
beforeEach(() => {
  vi.stubGlobal('matchMedia', (q: string) => ({ matches: q.includes('min-width'), media: q, addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {} }))
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  vi.mocked(api).mockResolvedValue([])
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
})

const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
const show = (room: Partial<Room> | null) =>
  act(async () => root.render(
    <QueryClientProvider client={client}>
      <App><RoomFormModal room={room} onClose={() => {}} /></App>
    </QueryClientProvider>))
const field = (label: string) => {
  const item = Array.from(document.querySelectorAll('.ant-form-item')).find((i) => i.querySelector('label')?.textContent === label)!
  return item.querySelector<HTMLInputElement | HTMLTextAreaElement>('input, textarea')!
}

test('Thêm phòng sau khi sửa phòng thì form trống (dòng 3)', async () => {
  await show({ id: 7, roomNumber: '101', floor: 3, note: 'cũ' } as Partial<Room>)
  await vi.waitFor(() => expect(field('Số phòng').value).toBe('101'))
  await show(null)
  await show({})
  await vi.waitFor(() => expect(document.querySelector('.ant-modal-title')?.textContent).toBe('Thêm phòng'))
  expect(field('Số phòng').value).toBe('')
  expect(field('Ghi chú').value).toBe('')
  expect(field('Tầng').value).toBe('1')
})
