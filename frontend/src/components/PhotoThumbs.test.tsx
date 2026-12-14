// @vitest-environment jsdom
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { blobUrl } from '../api/client'
import { PhotoThumbs } from './PhotoThumbs'

vi.mock('../api/client', async (original) => ({ ...(await original<object>()), blobUrl: vi.fn() }))

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true

let root: Root
let revoke: ReturnType<typeof vi.fn>
beforeEach(() => {
  revoke = vi.fn()
  URL.revokeObjectURL = revoke as unknown as typeof URL.revokeObjectURL
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  document.body.innerHTML = ''
})

test('đóng trước khi ảnh tải xong vẫn thu hồi URL (dòng 41)', async () => {
  let finish!: (url: string) => void
  vi.mocked(blobUrl).mockImplementation((path: string) =>
    path === '/files/a' ? Promise.resolve('blob:1') : new Promise<string>((ok) => { finish = ok }))
  await act(async () => root.render(<PhotoThumbs ids={['a', 'b']} />))
  act(() => root.unmount())
  await act(async () => finish('blob:2'))
  expect(revoke).toHaveBeenCalledWith('blob:1')
  expect(revoke).toHaveBeenCalledWith('blob:2')
})

test('biên bản 13 ảnh hiện đủ 13 ảnh (C5)', async () => {
  vi.mocked(blobUrl).mockImplementation(async (path: string) => `blob:${path.slice('/files/'.length)}`)
  const ids = Array.from({ length: 13 }, (_, i) => `p${i + 1}`)
  await act(async () => root.render(<PhotoThumbs ids={ids} />))
  await vi.waitFor(() => expect(document.querySelectorAll('img')).toHaveLength(13))
  expect(Array.from(document.querySelectorAll('img')).map((i) => i.alt)).toEqual(ids.map((_, i) => `Ảnh ${i + 1}`))
  act(() => root.unmount())
})

test('ảnh tải lỗi hiện ô "Không tải được ảnh" (lát 29)', async () => {
  vi.mocked(blobUrl).mockImplementation((path: string) => (path === '/files/b' ? Promise.reject(new Error('404')) : Promise.resolve('blob:a')))
  await act(async () => root.render(<PhotoThumbs ids={['a', 'b']} />))
  await vi.waitFor(() => expect(document.body.textContent).toContain('Không tải được ảnh'))
  expect(document.querySelectorAll('img')).toHaveLength(1)
  act(() => root.unmount())
})
