// @vitest-environment jsdom
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { DataTable } from './DataTable'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true

let wide: boolean
let root: Root
beforeEach(() => {
  wide = true
  // antd's breakpoints ask "(min-width: …)": a wide screen answers yes to every one, a phone to none.
  vi.stubGlobal('matchMedia', (q: string) => ({
    matches: wide && q.includes('min-width'), addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {},
  }))
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
})

const long = 'Nguyễn Thị Phương Thảo Nguyễn Thị Phương Thảo Nguyễn Thị Phương Thảo Nguyễn'
const render = () => act(async () => root.render(
  <DataTable rowKey="id" dataSource={[{ id: 1, name: long }]} columns={[{ title: 'Họ tên', dataIndex: 'name', ellipsis: true }]} />))

test('màn rộng: bảng không cuộn ngang, chữ dài cắt bằng dấu ba chấm, rê chuột thấy đủ', async () => {
  await render()
  expect(document.querySelector('.ant-table-scroll-horizontal')).toBeNull()
  const cell = document.querySelector('td.ant-table-cell-ellipsis')
  expect(cell).not.toBeNull()
  expect(cell!.querySelector('[title]')?.getAttribute('title') ?? cell!.getAttribute('title')).toBe(long)
})

test('màn hẹp: bảng cuộn trong khung của nó', async () => {
  wide = false
  await render()
  expect(document.querySelector('.ant-table-scroll-horizontal')).not.toBeNull()
})
