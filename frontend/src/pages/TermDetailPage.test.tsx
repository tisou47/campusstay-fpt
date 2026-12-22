// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { ApiErrorResponse, api } from '../api/client'
import type { Term } from '../api/types'
import { Round2Card } from '../components/Round2Modal'
import { formatVnd } from '../lib/format'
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

// ---- Đợt 2 ----

const TERM: Term = {
  id: 5, season: 'SPRING', year: 2027, code: 'SPRING_2027', name: 'Spring2027', startDate: '2027-01-01', endDate: '2027-05-01',
  renewalOpenAt: null, renewalCloseAt: null, registrationOpenAt: null, registrationCloseAt: null, status: 'ACTIVE',
  round2OpenAt: null, round2CloseAt: null, round2MoveInOn: null,
}
const SET = { ...TERM, round2OpenAt: '2027-01-10T01:00:00Z', round2CloseAt: '2027-01-20T10:00:00Z', round2MoveInOn: '2027-01-31' }

const renderRound2 = async (term: Term, canEdit: boolean, answer?: (path: string, init?: RequestInit) => unknown) => {
  vi.mocked(api).mockImplementation(async (path: string, init?: RequestInit) => {
    const a = answer?.(path, init)
    if (a !== undefined) return a
    if (path === '/admin/terms/5/prices') return [{ roomTypeId: 1, roomTypeCode: 'R4', roomTypeName: 'Phòng 4 người', roomTypeActive: true, price: 6000000 }]
    return undefined
  })
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}><App><Round2Card term={term} canEdit={canEdit} /></App></QueryClientProvider>))
}
const btn = (text: string) => Array.from(document.querySelectorAll<HTMLButtonElement>('button')).find((b) => b.textContent?.replace(/\s/g, '') === text.replace(/\s/g, ''))
const pickDay = async (el: HTMLInputElement, day: string) => {
  await act(async () => {
    el.dispatchEvent(new MouseEvent('mousedown', { bubbles: true }))
    el.focus()
    Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')!.set!.call(el, day)
    el.dispatchEvent(new Event('input', { bubbles: true }))
  })
  await act(async () => { el.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', bubbles: true })) })
}

test('đợt 2: kỳ đang diễn ra, quản lý đặt được; nhập ngày vào ở thì thấy giá từng loại phòng', async () => {
  await renderRound2(TERM, true)
  expect(document.body.textContent).toContain('Đăng ký đợt 2')
  await act(async () => btn('Đặt đợt 2')!.click())
  const moveIn = await vi.waitFor(() => {
    const el = document.querySelector<HTMLInputElement>('.ant-modal #round2_moveInOn')
    expect(el).not.toBeNull()
    return el!
  })
  await pickDay(moveIn, '31/01/2027')
  await vi.waitFor(() => expect(document.querySelector('.ant-modal')!.textContent).toContain(formatVnd(4500000)))
  expect(document.querySelector('.ant-modal')!.textContent).toContain('Phòng 4 người')
})

test('đợt 2: đã đặt thì hiện ba mốc, Sửa và Bỏ đợt 2 có hỏi lại', async () => {
  await renderRound2(SET, true, (_path, init) => (init?.method === 'DELETE' ? SET : undefined))
  expect(document.body.textContent).toContain('31/01/2027')
  expect(document.body.textContent).toContain('Ngày vào ở')
  expect(btn('Sửa')).toBeTruthy()
  await act(async () => btn('Bỏ đợt 2')!.click())
  expect(vi.mocked(api).mock.calls.some(([, i]) => i?.method === 'DELETE')).toBe(false)
  await vi.waitFor(() => expect(document.querySelector('.ant-popconfirm')).not.toBeNull())
  await act(async () => document.querySelector<HTMLButtonElement>('.ant-popconfirm .ant-btn-primary')!.click())
  await vi.waitFor(() => expect(vi.mocked(api).mock.calls.some(([p, i]) => p === '/admin/terms/5/round2' && i?.method === 'DELETE')).toBe(true))
})

test('đợt 2: lỗi 409 thì hiện đúng chữ máy chủ trả', async () => {
  await renderRound2(SET, true, (_path, init) => {
    if (init?.method === 'DELETE') throw new ApiErrorResponse(409, 'ROUND2_HAS_APPLICATIONS', 'Đã có đơn đăng ký đợt 2, không bỏ được.', null)
    return undefined
  })
  await act(async () => btn('Bỏ đợt 2')!.click())
  await vi.waitFor(() => expect(document.querySelector('.ant-popconfirm')).not.toBeNull())
  await act(async () => document.querySelector<HTMLButtonElement>('.ant-popconfirm .ant-btn-primary')!.click())
  await vi.waitFor(() => expect(document.body.textContent).toContain('Đã có đơn đăng ký đợt 2, không bỏ được.'))
})

test('đợt 2: nhân viên chỉ xem; kỳ nháp không có khối này', async () => {
  await renderRound2(SET, false)
  expect(document.body.textContent).toContain('31/01/2027')
  expect(btn('Sửa')).toBeUndefined()
  expect(btn('Bỏ đợt 2')).toBeUndefined()
  await act(async () => root.render(null))
  await renderRound2(TERM, false)
  expect(btn('Đặt đợt 2')).toBeUndefined()
  await act(async () => root.render(null))
  await renderRound2({ ...TERM, status: 'DRAFT' }, true)
  expect(document.body.textContent).not.toContain('Đăng ký đợt 2')
})
