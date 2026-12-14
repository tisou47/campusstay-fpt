// @vitest-environment jsdom
import { QueryClient, QueryClientProvider, useQuery } from '@tanstack/react-query'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { QueryState } from './QueryState'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true

let root: Root
beforeEach(() => {
  const media = { matches: false, addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {} }
  vi.stubGlobal('matchMedia', () => media)
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
})

function Probe<T>({ fn, isEmpty, empty }: { fn: () => Promise<T>; isEmpty?: (d: T) => boolean; empty?: string }) {
  const q = useQuery({ queryKey: ['probe'], queryFn: fn })
  return <QueryState query={q} isEmpty={isEmpty} empty={empty}>{(d) => <span id="data">{String(d)}</span>}</QueryState>
}
const render = (node: React.ReactNode) =>
  act(async () => root.render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>{node}</QueryClientProvider>))
const button = (text: string) => Array.from(document.querySelectorAll('button')).find((b) => b.textContent?.replace(/\s/g, '') === text)

test('lỗi thì báo không tải được và có nút Thử lại; bấm thì tải lại', async () => {
  const fn = vi.fn().mockRejectedValueOnce(new Error('500')).mockResolvedValueOnce(5)
  await render(<Probe fn={fn} />)
  await vi.waitFor(() => expect(document.body.textContent).toContain('Không tải được'))
  expect(document.getElementById('data')).toBeNull()

  await act(async () => button('Thửlại')!.click())
  await vi.waitFor(() => expect(document.getElementById('data')?.textContent).toBe('5'))
  expect(document.body.textContent).not.toContain('Không tải được')
  expect(fn).toHaveBeenCalledTimes(2)
})

test('trống thì hiện câu vì sao trống', async () => {
  await render(<Probe fn={async () => [] as number[]} isEmpty={(d) => d.length === 0} empty="Chưa có đơn nào ở kỳ này." />)
  await vi.waitFor(() => expect(document.body.textContent).toContain('Chưa có đơn nào ở kỳ này.'))
  expect(document.getElementById('data')).toBeNull()
})

test('đang tải thì hiện khung xám', async () => {
  await render(<Probe fn={() => new Promise<number>(() => {})} />)
  expect(document.querySelector('.ant-skeleton')).not.toBeNull()
  expect(document.getElementById('data')).toBeNull()
})

test('truy vấn đang tắt (enabled: false) không hiện khung xám mãi', async () => {
  function Off() {
    const q = useQuery({ queryKey: ['off'], queryFn: async () => 1, enabled: false })
    return <QueryState query={q}>{(d) => <span>{d}</span>}</QueryState>
  }
  await render(<Off />)
  expect(document.querySelector('.ant-skeleton')).toBeNull()
})

test('làm mới thất bại khi đã có số: giữ số cũ, báo lỗi kèm Thử lại', async () => {
  let fail = false
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  function Probe2() {
    const q = useQuery({ queryKey: ['p2'], queryFn: async () => { if (fail) throw new Error('x'); return 'số cũ' } })
    return <QueryState query={q}>{(d) => <span id="data">{d}</span>}</QueryState>
  }
  await act(async () => root.render(<QueryClientProvider client={client}><Probe2 /></QueryClientProvider>))
  await vi.waitFor(() => expect(document.getElementById('data')?.textContent).toBe('số cũ'))
  fail = true
  await act(async () => { await client.refetchQueries({ queryKey: ['p2'] }).catch(() => {}) })
  await vi.waitFor(() => expect(button('Thửlại')).toBeTruthy())
  expect(document.getElementById('data')?.textContent).toBe('số cũ')
})
