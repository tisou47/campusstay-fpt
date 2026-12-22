// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api } from '../api/client'
import type { StaffingBoard, StaffPerson } from '../api/types'
import { useAuth } from '../auth/AuthContext'
import { StaffingPage } from './StaffingPage'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))
vi.mock('../auth/AuthContext', () => ({ useAuth: vi.fn() }))

const morning = { weekday: 1, startsAt: '06:00', endsAt: '14:00' }
const quay: StaffPerson = {
  id: 7, fullName: 'Trần Quầy', email: 'quay@campusstay.test', onDuty: true, heldTickets: 2,
  buildings: [{ id: 1, code: 'DOM_A' }], custom: false, shifts: [morning], template: [morning],
}
const dem: StaffPerson = {
  id: 8, fullName: null, email: 'dem@campusstay.test', onDuty: false, heldTickets: 0,
  buildings: [], custom: true, shifts: [{ weekday: 7, startsAt: '22:00', endsAt: '06:00' }], template: [],
}
const board = (editable: boolean): StaffingBoard => ({
  week: '2026-12-07', editable, people: [quay, dem], gaps: [{ buildingId: 2, buildingCode: 'DOM_B', kind: 'NO_STAFF' }],
})

let root: Root
let editable: boolean
beforeEach(() => {
  const media = { matches: false, addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {} }
  vi.stubGlobal('matchMedia', () => media)
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  editable = true
  vi.mocked(api).mockImplementation(async (path: string, init?: RequestInit) => {
    if (path === '/admin/buildings') return [{ id: 1, code: 'DOM_A', active: true }, { id: 2, code: 'DOM_B', active: true }]
    if (path.startsWith('/admin/staffing?') || path === '/admin/staffing') return board(editable)
    if (path.endsWith('/transfer')) return { moved: 2 }
    if (init?.method) return undefined
    return []
  })
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
  vi.mocked(api).mockReset()
})

const render = async (role = 'DORM_MANAGER') => {
  vi.mocked(useAuth).mockReturnValue({ user: { roles: [role] } } as unknown as ReturnType<typeof useAuth>)
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient()}><MemoryRouter><App><StaffingPage /></App></MemoryRouter></QueryClientProvider>))
  await vi.waitFor(() => expect(document.body.textContent).toContain('quay@campusstay.test'))
}
const text = () => document.body.textContent ?? ''
const button = (label: string) =>
  [...document.querySelectorAll('button')].find((b) => b.textContent?.replace(/\s/g, '') === label.replace(/\s/g, ''))
const calls = (method: string) => vi.mocked(api).mock.calls.filter(([, i]) => i?.method === method)
const openPerson = async (name: string) => {
  await act(async () => (document.querySelector(`[data-testid="person-${name}"]`) as HTMLElement).click())
  await vi.waitFor(() => expect(document.querySelector('.ant-drawer')).toBeTruthy())
}
const drawer = () => document.querySelector('.ant-drawer') as HTMLElement

test('each person on a row, their shifts under the day, who is on duty and whose week is its own', async () => {
  await render()
  expect(text()).toContain('Trần Quầy')
  expect(text()).toContain('06:00–14:00')
  expect(text()).toContain('22:00–06:00 (hôm sau)')
  expect(text()).toContain('Đang trực')
  expect(text()).toContain('Tuần sửa riêng')
  expect(text()).toContain('07/12 – 13/12/2026')
})

test('a building with nobody is called out at the top', async () => {
  await render()
  expect(document.querySelector('.ant-alert')?.textContent).toContain('DOM_B')
})

test('the week buttons move one week at a time and back to this one', async () => {
  await render()
  await act(async () => button('Tuần sau')!.click())
  await vi.waitFor(() => expect(vi.mocked(api)).toHaveBeenCalledWith('/admin/staffing?week=2026-12-14'))
  await act(async () => button('Tuần trước')!.click())
  await act(async () => button('Tuần trước')!.click())
  await vi.waitFor(() => expect(vi.mocked(api)).toHaveBeenCalledWith('/admin/staffing?week=2026-11-30'))
})

test('saving one part keeps the drawer open and what is being typed in another', async () => {
  await render()
  await openPerson('7')
  await act(async () => button('Thêm ca')!.click())
  const ends = drawer().querySelectorAll('input[aria-label="Giờ kết thúc"]')
  expect(ends).toHaveLength(2)
  await act(async () => button('Lưu tòa')!.click())
  await vi.waitFor(() => expect(calls('PUT').some(([p]) => p === '/admin/staffing/7/buildings')).toBe(true))
  expect(JSON.parse(String(calls('PUT')[0][1]!.body))).toEqual({ buildingIds: [1] })
  expect(document.querySelector('.ant-drawer-open')).toBeTruthy()
  expect(drawer().querySelectorAll('input[aria-label="Giờ kết thúc"]')).toHaveLength(2)
})

test('the template and this week save to their own places, and a week of its own can go back', async () => {
  await render()
  await openPerson('8')
  await act(async () => button('Lưu ca tuần này')!.click())
  await vi.waitFor(() => expect(calls('PUT').some(([p]) => p === '/admin/staffing/8/weeks/2026-12-07')).toBe(true))
  await vi.waitFor(() => expect(button('Trở về mẫu')!.disabled).toBe(false))
  await act(async () => button('Trở về mẫu')!.click())
  await vi.waitFor(() => expect(calls('DELETE').some(([p]) => p === '/admin/staffing/8/weeks/2026-12-07')).toBe(true))
  await act(async () => (drawer().querySelector('input[value="TEMPLATE"]') as HTMLInputElement).click())
  await vi.waitFor(() => expect(button('Lưu mẫu')!.disabled).toBe(false))
  await act(async () => button('Lưu mẫu')!.click())
  await vi.waitFor(() => expect(calls('PUT').some(([p]) => p === '/admin/staffing/8/template')).toBe(true))
})

test('sending the tickets back says they may come back to the same person', async () => {
  await render()
  await openPerson('7')
  expect(drawer().textContent).toContain('lượt tự giao sau có thể giao lại cho người này')
  await act(async () => button('Chuyển phiếu')!.click())
  await vi.waitFor(() => expect(calls('POST').some(([p]) => p === '/admin/staffing/7/tickets/transfer')).toBe(true))
  expect(JSON.parse(String(calls('POST')[0][1]!.body))).toEqual({ toUserId: null })
})

test('a week passed, or someone who may not edit, only reads', async () => {
  editable = false
  await render('DORM_STAFF')
  await openPerson('7')
  expect(button('Lưu tòa')).toBeUndefined()
  expect(button('Lưu mẫu')).toBeUndefined()
  expect(button('Chuyển phiếu')).toBeUndefined()
  expect(drawer().textContent).toContain('06:00–14:00')
})

const ends = () => [...drawer().querySelectorAll('input[aria-label="Giờ kết thúc"]')].map((i) => (i as HTMLInputElement).value)
const pick = async (mode: 'WEEK' | 'TEMPLATE') =>
  act(async () => (drawer().querySelector(`input[value="${mode}"]`) as HTMLInputElement).click())
const saved = async (label: string, method: string, path: string) => {
  await vi.waitFor(() => expect(button(label)!.disabled).toBe(false))
  await act(async () => button(label)!.click())
  await vi.waitFor(() => expect(calls(method).some(([p]) => p === path)).toBe(true))
  await vi.waitFor(() => expect(button(label)?.disabled ?? false).toBe(false))
}

test('going back to the template shows the template\'s shifts, not the week just dropped', async () => {
  await render()
  await openPerson('8')
  expect(ends()).toEqual(['06:00'])
  await saved('Trở về mẫu', 'DELETE', '/admin/staffing/8/weeks/2026-12-07')
  await vi.waitFor(() => expect(ends()).toEqual([]))
})

test('a template just saved shows in a week that follows it', async () => {
  await render()
  await openPerson('7')
  await pick('TEMPLATE')
  await act(async () => button('Thêm ca')!.click())
  await saved('Lưu mẫu', 'PUT', '/admin/staffing/7/template')
  await pick('WEEK')
  expect(ends()).toEqual(['14:00', '16:00'])
})

test('a week being edited keeps what was typed when the template is saved', async () => {
  await render()
  await openPerson('7')
  const end = drawer().querySelector('input[aria-label="Giờ kết thúc"]') as HTMLInputElement
  const setValue = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')!.set!
  await act(async () => {
    setValue.call(end, '15:00')
    end.dispatchEvent(new Event('input', { bubbles: true }))
  })
  await pick('TEMPLATE')
  await act(async () => button('Thêm ca')!.click())
  await saved('Lưu mẫu', 'PUT', '/admin/staffing/7/template')
  await pick('WEEK')
  expect(ends()).toEqual(['15:00'])
})
