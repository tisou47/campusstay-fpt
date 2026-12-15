// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api } from '../api/client'
import type { RoomExplanationView } from '../api/types'
import { RoomExplanation } from './RoomExplanation'

vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true

const GOOD: RoomExplanationView = {
  studentIds: [12, 11],
  explanation: { tomTat: 'Bạn 1 và Bạn 2 hợp nhau.', diemHop: ['Cùng ngủ sớm'], canLuuY: ['Bạn 2 hay mở nhạc'] },
}
const NAMES: Record<number, string> = { 11: 'Trần Văn B', 12: 'Nguyễn Văn A' }

let root: Root
beforeEach(() => {
  vi.stubGlobal('matchMedia', (q: string) => ({ matches: q.includes('min-width'), media: q, addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {} }))
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  vi.mocked(api).mockReset()
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
})

const client = new QueryClient()
// The same key as in RoomDrawer: another room is another block.
const show = (roomId = 3, surveyed = 2) =>
  act(async () => root.render(
    <QueryClientProvider client={client}>
      <App><RoomExplanation key={`7-${roomId}`} batchId={7} roomId={roomId} surveyed={surveyed} name={(id) => NAMES[id]} /></App>
    </QueryClientProvider>))
const text = () => document.body.textContent ?? ''
const button = () => document.querySelector<HTMLButtonElement>('button')!
const click = () => act(async () => { button().click() })
const seen = (s: string) => vi.waitFor(() => act(async () => { if (!text().includes(s)) throw new Error(`chưa có: ${s}`) }))

test('có kết quả: một lời gọi, tóm tắt, các ý, tên thật và lời nhắc', async () => {
  vi.mocked(api).mockResolvedValue(GOOD)
  await show()
  expect(button().textContent).toBe('Giải thích bằng AI')
  await click()
  await seen('Bạn 1 và Bạn 2 hợp nhau.')
  expect(vi.mocked(api).mock.calls).toEqual([['/admin/allocation-batches/7/rooms/3/explanation', { method: 'POST' }]])
  for (const s of ['Giải thích của AI', 'AI viết', 'Bạn 1: Nguyễn Văn A', 'Bạn 2: Trần Văn B', 'Hợp nhau', 'Cùng ngủ sớm', 'Cần lưu ý', 'Bạn 2 hay mở nhạc',
    'Do AI viết, chỉ để tham khảo, không quyết định việc xếp phòng.']) expect(text()).toContain(s)
})

test('đang tải: nút quay', async () => {
  vi.mocked(api).mockReturnValue(new Promise(() => {}))
  await show()
  await click()
  await vi.waitFor(() => expect(button().className).toContain('ant-btn-loading'))
})

test.each([
  ['AI không trả lời', () => vi.mocked(api).mockResolvedValueOnce({ ...GOOD, explanation: null })],
  ['lời gọi hỏng', () => vi.mocked(api).mockRejectedValueOnce(new Error('mất mạng'))],
])('%s: báo nhẹ, thử lại thì có', async (_, fail) => {
  fail()
  vi.mocked(api).mockResolvedValueOnce(GOOD)
  await show()
  await click()
  await seen('Chưa có giải thích của AI')
  expect(document.querySelector('.ant-message-error')).toBeNull()
  expect(button().textContent).toBe('Thử lại')
  await click()
  await seen('Bạn 1 và Bạn 2 hợp nhau.')
  expect(text()).not.toContain('Chưa có giải thích của AI')
})

test('kết quả về muộn không hiện ở phòng khác', async () => {
  let answer: (v: RoomExplanationView) => void = () => {}
  vi.mocked(api).mockReturnValue(new Promise((r) => { answer = r }))
  await show(3)
  await click()
  await show(4)
  await act(async () => { answer(GOOD) })
  await act(async () => { await new Promise((r) => setTimeout(r, 50)) })
  expect(text()).not.toContain('hợp nhau.')
  expect(button().className).not.toContain('ant-btn-loading')
})

test('dưới 2 người làm khảo sát: nút mờ kèm lý do', async () => {
  await show(3, 1)
  expect(button().disabled).toBe(true)
  expect(text()).toContain('Cần ít nhất 2 người trong phòng đã làm khảo sát')
})

test('chữ thuần: thẻ HTML hiện nguyên chữ', async () => {
  vi.mocked(api).mockResolvedValue({ ...GOOD, explanation: { tomTat: '<b>x</b>', diemHop: [], canLuuY: [] } })
  await show()
  await click()
  await seen('<b>x</b>')
  expect(document.querySelector('b')).toBeNull()
})

test('không có điều cần lưu ý thì không hiện tiêu đề', async () => {
  vi.mocked(api).mockResolvedValue({ ...GOOD, explanation: { ...GOOD.explanation!, canLuuY: [] } })
  await show()
  await click()
  await seen('Cùng ngủ sớm')
  expect(text()).not.toContain('Cần lưu ý')
})
