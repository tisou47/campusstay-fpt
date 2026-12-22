// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api, ApiErrorResponse } from '../api/client'
import type { TerminationDecision } from '../api/types'
import { useAuth } from '../auth/AuthContext'
import { TerminationsPage } from './TerminationsPage'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))
vi.mock('../auth/AuthContext', () => ({ useAuth: vi.fn() }))

const late: TerminationDecision = {
  id: 1, bookingId: 41, studentCode: 'SE180001', fullName: 'Trần An', termName: 'Fall2026', room: 'DOM_A-101', bedLabel: 'B1',
  reason: 'DISCIPLINE', note: 'Vi phạm nội quy nhiều lần', leaveBy: '2026-12-07', status: 'OVERDUE', createdBy: 'Quản lý A',
  createdAt: '2026-12-01T03:00:00Z', cancelledBy: null, cancelledAt: null, cancelReason: null,
}
const rows: TerminationDecision[] = [
  late,
  { ...late, id: 2, studentCode: 'SE180002', reason: 'SCHOOL', status: 'OPEN' },
  { ...late, id: 3, studentCode: 'SE180003', status: 'LEAVING' },
  { ...late, id: 4, studentCode: 'SE180004', status: 'LEFT' },
  { ...late, id: 5, studentCode: 'SE180005', status: 'CANCELLED', cancelledBy: 'Quản lý B', cancelledAt: '2026-12-02T03:00:00Z', cancelReason: 'Đã xem xét lại' },
]
const stay = {
  studentCode: 'SE200001', fullName: 'Lê Bình', buildingCode: 'DOM_A', roomNumber: '102', bedLabel: 'B2', termName: 'Fall2026',
  startDate: '2026-09-07', endDate: '2026-12-31', terminationReason: null, leaveBy: null,
}
const stays = [
  { ...stay, id: 51, status: 'CHECKED_IN' },
  { ...stay, id: 52, status: 'ASSIGNED', termName: 'Spring2027' },
]

let root: Root
let base: (path: string, init?: RequestInit) => Promise<unknown>
beforeEach(() => {
  const media = { matches: false, addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {} }
  vi.stubGlobal('matchMedia', () => media)
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  base = async (path, init) => {
    if (path.startsWith('/admin/terminations?')) return { items: rows, total: rows.length, page: 0, size: 20 }
    if (path.startsWith('/admin/terminations/preview')) {
      return { nextTerms: [{ applicationId: 9, termName: 'Spring2027', status: 'ALLOCATED', refund: 3000000 }] }
    }
    if (path.startsWith('/admin/front-desk')) return stays
    if (path === '/clock') return { now: '2026-12-09T03:00:00Z', zone: 'Asia/Ho_Chi_Minh', demo: false, offsetSeconds: 0 }
    if (init?.method === 'POST') return { ...late, status: 'CANCELLED' }
    return []
  }
  vi.mocked(api).mockImplementation(base as typeof api)
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
  vi.mocked(api).mockReset()
})

const text = () => document.body.textContent
const render = async (role = 'DORM_MANAGER') => {
  vi.mocked(useAuth).mockReturnValue({ user: { roles: [role] } } as unknown as ReturnType<typeof useAuth>)
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient()}><MemoryRouter><App><TerminationsPage /></App></MemoryRouter></QueryClientProvider>))
  await vi.waitFor(() => expect(text()).toContain('SE180005'))
}
const squash = (s?: string | null) => s?.replace(/\s/g, '')
const button = (label: string) => [...document.querySelectorAll('button')].filter((b) => squash(b.textContent) === squash(label)).at(-1)
const click = async (label: string) => {
  const b = await vi.waitFor(() => { expect(button(label)?.disabled).toBe(false); return button(label)! })
  await act(async () => b.click())
}
const open = (id: number) => act(async () => (document.querySelector(`[data-testid="open-${id}"]`) as HTMLElement).click())
const type = (label: string, value: string) => act(async () => {
  const el = document.querySelector(`[aria-label="${label}"]`) as HTMLInputElement | HTMLTextAreaElement
  Object.getOwnPropertyDescriptor(Object.getPrototypeOf(el), 'value')!.set!.call(el, value)
  el.dispatchEvent(new Event('input', { bubbles: true }))
})
const options = () => [...document.querySelectorAll<HTMLElement>('.ant-select-item-option')]
const choose = async (label: string, option: string) => {
  const select = document.querySelector(`[aria-label="${label}"]`)!.closest('.ant-select') as HTMLElement
  await act(async () => { select.dispatchEvent(new MouseEvent('mousedown', { bubbles: true })) })
  const item = await vi.waitFor(() => {
    const o = options().find((e) => e.textContent?.includes(option))
    expect(o).toBeTruthy()
    return o!
  })
  await act(async () => item.click())
}
const pickDay = async (day: string) => {
  const el = document.querySelector<HTMLInputElement>('.ant-modal .ant-picker input')!
  await act(async () => {
    el.dispatchEvent(new MouseEvent('mousedown', { bubbles: true }))
    el.focus()
    Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')!.set!.call(el, day)
    el.dispatchEvent(new Event('input', { bubbles: true }))
  })
  await act(async () => { el.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', bubbles: true })) })
}
const posts = (path: string) => vi.mocked(api).mock.calls.filter(([p, i]) => p === path && i?.method === 'POST')
const fill = async (reason: string) => {
  await click('Ra quyết định')
  await type('Sinh viên', 'SE20')
  await choose('Sinh viên', 'Fall2026')
  await choose('Lý do', reason)
  await type('Ghi chú cho sinh viên', 'Vi phạm nội quy nhiều lần')
  await pickDay('15/12/2026')
}

test('bảng hiện đủ năm trạng thái, lý do, hạn; lọc gửi lên máy chủ', async () => {
  await render()
  for (const t of ['Quá hạn', 'Chờ rời', 'Đang quyết toán', 'Đã rời', 'Đã hủy', 'Kỷ luật', 'Từ phía nhà trường', '07/12/2026', 'DOM_A-101', 'Quản lý A']) {
    expect(text()).toContain(t)
  }
  await choose('Trạng thái', 'Quá hạn')
  await vi.waitFor(() => expect(vi.mocked(api).mock.calls.some(([p]) => String(p).includes('status=OVERDUE'))).toBe(true))
})

test('nhân viên chỉ xem', async () => {
  await render('DORM_STAFF')
  expect(button('Ra quyết định')).toBeUndefined()
  await open(1)
  await vi.waitFor(() => expect(text()).toContain('Vi phạm nội quy nhiều lần'))
  expect(button('Hủy quyết định')).toBeUndefined()
})

test('ra quyết định: chỉ chọn người đang ở, thấy đơn kỳ sau bị hủy, hỏi lại rồi mới gửi một lần', async () => {
  await render()
  await click('Ra quyết định')
  await type('Sinh viên', 'SE20')
  await vi.waitFor(() => expect(options()).toHaveLength(2))
  expect(options().map((o) => o.classList.contains('ant-select-item-option-disabled'))).toEqual([false, true])
  await choose('Sinh viên', 'Fall2026')
  await vi.waitFor(() => expect(text()).toContain('Đơn kỳ Spring2027 sẽ bị hủy, hoàn 3.000.000'))
  await choose('Lý do', 'Kỷ luật')
  expect(text()).toContain('không tự trừ điểm uy tín')
  await type('Ghi chú cho sinh viên', 'Vi phạm nội quy nhiều lần')
  await pickDay('15/12/2026')
  await click('Tiếp tục')
  await vi.waitFor(() => expect(text()).toContain('Ra quyết định này?'))
  expect(posts('/admin/terminations')).toHaveLength(0)
  const yes = button('Đồng ý ra quyết định')!
  await act(async () => { yes.click(); yes.click() })
  expect(posts('/admin/terminations')).toHaveLength(1)
  expect(JSON.parse(posts('/admin/terminations')[0][1]!.body as string)).toEqual({
    bookingId: 51, reason: 'DISCIPLINE', note: 'Vi phạm nội quy nhiều lần', leaveBy: '2026-12-15',
  })
  await vi.waitFor(() => expect(text()).toContain('Đã ra quyết định'))
}, 15000)

test('thiếu ô hoặc ghi chú quá ngắn thì chưa gửi', async () => {
  await render()
  await click('Ra quyết định')
  await type('Ghi chú cho sinh viên', '   ngắn     ')
  await click('Tiếp tục')
  await vi.waitFor(() => expect(text()).toContain('Chọn sinh viên'))
  expect(text()).toContain('Chọn lý do')
  expect(text()).toContain('Ghi chú phải dài 10–500 ký tự')
  expect(text()).toContain('Chọn hạn rời')
  expect(text()).not.toContain('Ra quyết định này?')
})

test('máy chủ từ chối thì báo lỗi và giữ nội dung đã nhập', async () => {
  await render()
  vi.mocked(api).mockImplementation((async (p: string, i?: RequestInit) => {
    if (p === '/admin/terminations') throw new ApiErrorResponse(409, 'ALREADY_TERMINATED', 'Sinh viên này đang có quyết định rời ký túc xá', null)
    return base(p, i)
  }) as typeof api)
  await fill('Từ phía nhà trường')
  await click('Tiếp tục')
  await click('Đồng ý ra quyết định')
  await vi.waitFor(() => expect(text()).toContain('Sinh viên này đang có quyết định rời ký túc xá'))
  expect((document.querySelector('[aria-label="Ghi chú cho sinh viên"]') as HTMLTextAreaElement).value).toBe('Vi phạm nội quy nhiều lần')
}, 15000)

test('hủy quyết định cần lý do và nhắc đơn kỳ sau không được khôi phục', async () => {
  await render()
  await open(3)
  expect(button('Hủy quyết định')).toBeUndefined()
  await open(1)
  await click('Hủy quyết định')
  await vi.waitFor(() => expect(text()).toContain('Đơn kỳ sau đã hủy không được khôi phục'))
  await click('Đồng ý hủy')
  await vi.waitFor(() => expect(text()).toContain('Lý do hủy phải dài 10–500 ký tự'))
  expect(posts('/admin/terminations/1/cancel')).toHaveLength(0)
  await type('Lý do hủy', 'Đã xem xét lại hồ sơ')
  await click('Đồng ý hủy')
  await vi.waitFor(() => expect(posts('/admin/terminations/1/cancel')).toHaveLength(1))
  expect(JSON.parse(posts('/admin/terminations/1/cancel')[0][1]!.body as string)).toEqual({ reason: 'Đã xem xét lại hồ sơ' })
  await vi.waitFor(() => expect(text()).toContain('Đã hủy quyết định'))
})

test('ghi chú là chuỗi dài liền thì ngắt dòng', async () => {
  await render()
  await open(1)
  const note = await vi.waitFor(() => {
    const p = [...document.querySelectorAll<HTMLElement>('.ant-drawer *')].find((e) => e.childElementCount === 0 && e.textContent === late.note)
    expect(p).toBeTruthy()
    return p!
  })
  expect(note.style.overflowWrap).toBe('anywhere')
})
