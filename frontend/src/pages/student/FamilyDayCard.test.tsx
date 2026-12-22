// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api, ApiErrorResponse } from '../../api/client'
import type { StudentFamilyDay } from '../../api/types'
import { FamilyDayCard } from './FamilyDayCard'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))

// 09:00–11:00 and 14:00–16:00 in Vietnam.
const OPEN: StudentFamilyDay = {
  id: 4, title: 'Ngày gia đình tháng 1', area: 'Sảnh tầng 1 tòa A', note: 'Mang theo giấy tờ tùy thân', heldOn: '2027-01-10',
  buildingCodes: ['DOM_A', 'DOM_B'], registrationClosesAt: '2027-01-08T10:00:00Z', maxGuests: 3, cancelReason: null, canRegister: true,
  slots: [
    { id: 11, startsAt: '2027-01-10T02:00:00Z', endsAt: '2027-01-10T04:00:00Z', remaining: 0 },
    { id: 12, startsAt: '2027-01-10T07:00:00Z', endsAt: '2027-01-10T09:00:00Z', remaining: 20 },
  ],
  registration: null,
}
const REGISTERED: StudentFamilyDay = {
  ...OPEN, canRegister: false,
  registration: { slotId: 12, startsAt: '2027-01-10T07:00:00Z', endsAt: '2027-01-10T09:00:00Z', canCancel: true, guests: [
    { id: 1, fullName: 'Trần Thị Hoa', relationship: 'Mẹ', birthYear: 1975, status: 'NOT_ARRIVED' },
    { id: 2, fullName: null, relationship: null, birthYear: null, status: 'LEFT' },
  ] },
}

let root: Root
let days: StudentFamilyDay[]
let refuse: ApiErrorResponse | null
let now: string
| null
beforeEach(() => {
  vi.stubGlobal('matchMedia', () => ({ matches: false, addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {} }))
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  days = [OPEN]
  refuse = null
  now = '2027-01-05T03:00:00Z'
  vi.mocked(api).mockImplementation(async (path: string, init?: RequestInit) => {
    if (init?.method) {
      if (refuse) throw refuse
      return REGISTERED
    }
    if (path === '/me/family-days') return days
    if (path === '/clock') return { now, zone: 'Asia/Ho_Chi_Minh' }
    throw new Error(path)
  })
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
})

const render = () => act(async () => root.render(
  <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}><App><FamilyDayCard /></App></QueryClientProvider>))
const text = () => document.body.textContent ?? ''
const button = (t: string, scope: ParentNode = document) =>
  Array.from(scope.querySelectorAll<HTMLButtonElement>('button')).filter((b) => b.textContent?.replace(/\s/g, '') === t.replace(/\s/g, '')).pop()
const modal = () => document.querySelector<HTMLElement>('.ant-modal-wrap:not([style*="display: none"]) .ant-modal')
const type = (el: HTMLInputElement, value: string) => act(async () => {
  Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')!.set!.call(el, value)
  el.dispatchEvent(new Event('input', { bubbles: true }))
})
const writes = () => vi.mocked(api).mock.calls.filter(([, i]) => i?.method)

test('không có ngày nào thì không hiện thẻ', async () => {
  days = []
  await render()
  await vi.waitFor(() => expect(vi.mocked(api)).toHaveBeenCalledWith('/me/family-days'))
  expect(text()).not.toContain('Ngày gia đình')
})

test('ngày mở đăng ký: đủ thông tin, khung giờ theo giờ Việt Nam', async () => {
  await render()
  await vi.waitFor(() => expect(text()).toContain('Ngày gia đình tháng 1'))
  expect(text()).toContain('10/01/2027')
  expect(text()).toContain('Sảnh tầng 1 tòa A')
  expect(text()).toContain('Mang theo giấy tờ tùy thân')
  expect(text()).toContain('08/01/2027 17:00') // registration closes, Vietnam time
  expect(button('Đăng ký người thân')).toBeTruthy()
})

test('đăng ký: khung hết chỗ bị khóa, có câu về tên người thân, gửi đủ người đã nhập', async () => {
  await render()
  await vi.waitFor(() => expect(button('Đăng ký người thân')).toBeTruthy())
  await act(async () => button('Đăng ký người thân')!.click())
  await vi.waitFor(() => expect(modal()).toBeTruthy())
  expect(modal()!.textContent).toContain('Tên người thân được dùng để kiểm tại quầy rồi tự xóa (mặc định sau 90 ngày).')
  const radios = [...modal()!.querySelectorAll<HTMLInputElement>('input[type=radio]')]
  expect(radios.map((r) => r.disabled)).toEqual([true, false])
  expect(modal()!.textContent).toContain('09:00–11:00 · hết chỗ')
  expect(modal()!.textContent).toContain('14:00–16:00 · còn 20 chỗ')
  await act(async () => radios[1].click())
  await type(modal()!.querySelector<HTMLInputElement>('input[aria-label="Họ tên người thân 1"]')!, '  Trần Thị Hoa ')
  await type(modal()!.querySelector<HTMLInputElement>('input[aria-label="Quan hệ người thân 1"]')!, 'Mẹ')
  await type(modal()!.querySelector<HTMLInputElement>('input[aria-label="Năm sinh người thân 1"]')!, '1975')
  await act(async () => button('Thêm người thân', modal()!)!.click())
  await type(modal()!.querySelector<HTMLInputElement>('input[aria-label="Họ tên người thân 2"]')!, 'Trần Văn Bé')
  await type(modal()!.querySelector<HTMLInputElement>('input[aria-label="Quan hệ người thân 2"]')!, 'Em')
  await type(modal()!.querySelector<HTMLInputElement>('input[aria-label="Năm sinh người thân 2"]')!, '2015')
  await act(async () => button('Đăng ký', modal()!)!.click())
  await vi.waitFor(() => expect(writes()).toHaveLength(1))
  const [path, init] = writes()[0]
  expect(path).toBe('/me/family-days/4/registration')
  expect(JSON.parse(init!.body as string)).toEqual({ slotId: 12, guests: [
    { fullName: 'Trần Thị Hoa', relationship: 'Mẹ', birthYear: 1975 },
    { fullName: 'Trần Văn Bé', relationship: 'Em', birthYear: 2015 },
  ] })
})

test('không cho thêm quá số người tối đa', async () => {
  days = [{ ...OPEN, maxGuests: 1 }]
  await render()
  await vi.waitFor(() => expect(button('Đăng ký người thân')).toBeTruthy())
  await act(async () => button('Đăng ký người thân')!.click())
  await vi.waitFor(() => expect(modal()).toBeTruthy())
  expect(button('Thêm người thân', modal()!)!.disabled).toBe(true)
  expect(modal()!.textContent).toContain('Tối đa 1 người')
})

test('máy chủ từ chối thì hiện câu của máy chủ và giữ chữ đã nhập', async () => {
  refuse = new ApiErrorResponse(422, 'ADULT_REQUIRED', 'Cần ít nhất một người từ 18 tuổi.', null)
  await render()
  await vi.waitFor(() => expect(button('Đăng ký người thân')).toBeTruthy())
  await act(async () => button('Đăng ký người thân')!.click())
  await vi.waitFor(() => expect(modal()).toBeTruthy())
  await act(async () => modal()!.querySelectorAll<HTMLInputElement>('input[type=radio]')[1].click())
  await type(modal()!.querySelector<HTMLInputElement>('input[aria-label="Họ tên người thân 1"]')!, 'Trần Văn Bé')
  await type(modal()!.querySelector<HTMLInputElement>('input[aria-label="Quan hệ người thân 1"]')!, 'Em')
  await type(modal()!.querySelector<HTMLInputElement>('input[aria-label="Năm sinh người thân 1"]')!, '2015')
  await act(async () => button('Đăng ký', modal()!)!.click())
  await vi.waitFor(() => expect(text()).toContain('Cần ít nhất một người từ 18 tuổi.'))
  expect(modal()!.querySelector<HTMLInputElement>('input[aria-label="Họ tên người thân 1"]')!.value).toBe('Trần Văn Bé')
})

test('đã đăng ký: khung giờ, từng người với trạng thái, tên đã xóa; hủy phải hỏi lại', async () => {
  days = [REGISTERED]
  await render()
  await vi.waitFor(() => expect(text()).toContain('Trần Thị Hoa'))
  expect(text()).toContain('14:00–16:00')
  expect(text()).toContain('Mẹ · 1975')
  expect(text()).toContain('Chưa tới')
  expect(text()).toContain('Đã xóa tên')
  expect(text()).toContain('Đã ra')
  expect(button('Đăng ký người thân')).toBeUndefined()
  await act(async () => button('Hủy đăng ký')!.click())
  const ok = await vi.waitFor(() => document.querySelector<HTMLButtonElement>('.ant-popconfirm .ant-btn-primary')!)
  expect(writes()).toEqual([])
  await act(async () => ok.click())
  await vi.waitFor(() => expect(writes()).toEqual([['/me/family-days/4/registration', { method: 'DELETE' }]]))
})

test('không hủy được nữa thì không có nút; ngày bị hủy hiện lý do', async () => {
  days = [{ ...REGISTERED, registration: { ...REGISTERED.registration!, canCancel: false }, cancelReason: 'Mưa bão, dời sang tháng sau' }]
  await render()
  await vi.waitFor(() => expect(text()).toContain('Ngày gia đình đã bị hủy'))
  expect(text()).toContain('Mưa bão, dời sang tháng sau')
  expect(button('Hủy đăng ký')).toBeUndefined()
})

test('không đăng ký được thì nói vì sao: hết hạn, hoặc mọi khung đã hết chỗ', async () => {
  days = [{ ...OPEN, canRegister: false }]
  now = '2027-01-08T10:00:01Z'
  await render()
  await vi.waitFor(() => expect(text()).toContain('Đã hết hạn đăng ký'))
  expect(button('Đăng ký người thân')).toBeUndefined()
  await act(async () => root.render(null))
  days = [{ ...OPEN, canRegister: false, slots: OPEN.slots.map((s) => ({ ...s, remaining: 0 })) }]
  now = '2027-01-05T03:00:00Z'
  await render()
  await vi.waitFor(() => expect(text()).toContain('Các khung giờ đã hết chỗ'))
  expect(text()).not.toContain('Đã hết hạn đăng ký')
})

test('khung vừa đầy lúc gửi: ô đăng ký hiện số chỗ mới, chữ đã nhập còn nguyên', async () => {
  refuse = new ApiErrorResponse(409, 'SLOT_FULL', 'Khung giờ này đã hết chỗ.', null)
  await render()
  await vi.waitFor(() => expect(button('Đăng ký người thân')).toBeTruthy())
  await act(async () => button('Đăng ký người thân')!.click())
  await vi.waitFor(() => expect(modal()).toBeTruthy())
  await act(async () => modal()!.querySelectorAll<HTMLInputElement>('input[type=radio]')[1].click())
  await type(modal()!.querySelector<HTMLInputElement>('input[aria-label="Họ tên người thân 1"]')!, 'Trần Thị Hoa')
  await type(modal()!.querySelector<HTMLInputElement>('input[aria-label="Quan hệ người thân 1"]')!, 'Mẹ')
  await type(modal()!.querySelector<HTMLInputElement>('input[aria-label="Năm sinh người thân 1"]')!, '1975')
  days = [{ ...OPEN, canRegister: false, slots: OPEN.slots.map((s) => ({ ...s, remaining: 0 })) }]
  await act(async () => button('Đăng ký', modal()!)!.click())
  await vi.waitFor(() => expect(modal()!.textContent).toContain('14:00–16:00 · hết chỗ'))
  expect(vi.mocked(api).mock.calls.filter(([p]) => p === '/clock')).toHaveLength(2)
  expect(modal()!.querySelector<HTMLInputElement>('input[aria-label="Họ tên người thân 1"]')!.value).toBe('Trần Thị Hoa')
})
