// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api, ApiErrorResponse } from '../api/client'
import type { MaintenanceAction, MaintenanceDetail, MaintenanceRequest } from '../api/types'
import { useAuth } from '../auth/AuthContext'
import { MaintenancePage } from './MaintenancePage'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn(), blobUrl: vi.fn(async () => 'blob:x') }))
vi.mock('../auth/AuthContext', () => ({ useAuth: vi.fn() }))

const request: MaintenanceRequest = {
  id: 1, code: 'SC-000001', roomId: 3, roomLabel: 'DOM_A-101', buildingId: 1, category: 'PLUMBING', urgency: 'URGENT',
  status: 'IN_PROGRESS', description: 'Vòi rò nước', assigneeId: 7, assigneeEmail: 'quay@campusstay.test',
  reporterCode: 'SE180001', reporterName: 'Nguyễn Văn A', createdAt: '2026-11-02T14:15:00Z', resolvedAt: null, confirmBy: null,
  assetId: 12, assetCode: 'TS-000012', assetName: 'Vòi sen', checkRunCode: null,
}
const detail = (actions: MaintenanceAction[]): MaintenanceDetail => ({
  request, staffMayEnter: true, photoIds: ['p1'], actions,
  events: [{ at: '2026-11-02T14:15:00Z', actorLabel: 'Nguyễn Văn A', kind: 'CREATED', note: null },
           { at: '2026-11-03T01:00:00Z', actorLabel: 'quay@campusstay.test', kind: 'TAKEN', note: null }],
})

let root: Root
let actions: MaintenanceAction[]
beforeEach(() => {
  const media = { matches: false, addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {} }
  vi.stubGlobal('matchMedia', () => media)
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  actions = ['NOTE', 'RESOLVE']
  vi.mocked(api).mockImplementation(async (path: string) => {
    if (path.startsWith('/admin/maintenance-requests?')) return { items: [request], total: 1, page: 0, size: 20 }
    if (path.startsWith('/admin/maintenance-requests/1')) return detail(actions)
    return []
  })
  vi.mocked(useAuth).mockReturnValue({ user: { roles: ['DORM_STAFF'] } } as unknown as ReturnType<typeof useAuth>)
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
  vi.mocked(api).mockReset()
})

const render = async () => {
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient()}><MemoryRouter><App><MaintenancePage /></App></MemoryRouter></QueryClientProvider>))
  await vi.waitFor(() => expect(document.body.textContent).toContain('SC-000001'))
}
const button = (text: string) =>
  [...document.querySelectorAll('button')].find((b) => b.textContent?.replace(/\s/g, '') === text.replace(/\s/g, ''))
const openDetail = async () => {
  await act(async () => (document.querySelector('[data-testid="open-1"]') as HTMLElement).click())
  await vi.waitFor(() => expect(document.body.textContent).toContain('Nhận việc'))
}

test('lists tickets with code, room, category and urgency', async () => {
  await render()
  expect(document.body.textContent).toContain('DOM_A-101')
  expect(document.body.textContent).toContain('Nước / vệ sinh')
  expect(document.body.textContent).toContain('Khẩn')
  expect(document.body.textContent).toContain('Đang xử lý')
})

test('the detail shows the description, history and only the allowed buttons', async () => {
  await render()
  await openDetail()
  expect(document.body.textContent).toContain('Vòi rò nước')
  expect(document.body.textContent).toContain('Vòi sen · TS-000012')
  expect(document.body.textContent).toContain('Cho phép vào phòng khi vắng mặt')
  expect(button('Đã sửa xong')).toBeTruthy()
  expect(button('Ghi chú')).toBeTruthy()
  expect(button('Nhận việc')).toBeUndefined()
  expect(button('Giao việc')).toBeUndefined()
  expect(button('Hủy phiếu')).toBeUndefined()
})

test('marking fixed asks for a note and posts it', async () => {
  await render()
  await openDetail()
  await act(async () => button('Đã sửa xong')!.click())
  const box = await vi.waitFor(() => {
    const t = document.querySelector('textarea[aria-label="Kết quả sửa chữa"]') as HTMLTextAreaElement | null
    expect(t).toBeTruthy()
    return t!
  })
  await act(async () => button('Lưu')!.click())
  expect(vi.mocked(api).mock.calls.some(([p]) => String(p).endsWith('/resolve'))).toBe(false)

  const setValue = Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype, 'value')!.set!
  await act(async () => {
    setValue.call(box, 'Đã thay vòi')
    box.dispatchEvent(new Event('input', { bubbles: true }))
  })
  await act(async () => button('Lưu')!.click())
  await vi.waitFor(() => expect(vi.mocked(api)).toHaveBeenCalledWith('/admin/maintenance-requests/1/resolve',
    expect.objectContaining({ method: 'POST', body: JSON.stringify({ note: 'Đã thay vòi' }) })))
})

test('confirming the damage posts at once; not damaged asks for the reason', async () => {
  actions = ['NOTE', 'RESOLVE', 'CONFIRM_DAMAGE', 'NOT_DAMAGED']
  await render()
  await openDetail()
  await act(async () => button('Xác nhận hỏng')!.click())
  await vi.waitFor(() => expect(vi.mocked(api)).toHaveBeenCalledWith('/admin/maintenance-requests/1/confirm-damage',
    expect.objectContaining({ method: 'POST' })))
  await act(async () => button('Không hỏng')!.click())
  const box = await vi.waitFor(() => {
    const t = document.querySelector('textarea[aria-label="Lý do không hỏng"]') as HTMLTextAreaElement | null
    expect(t).toBeTruthy()
    return t!
  })
  await act(async () => {
    Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype, 'value')!.set!.call(box, 'Vòi vẫn kín')
    box.dispatchEvent(new Event('input', { bubbles: true }))
  })
  await act(async () => button('Lưu')!.click())
  await vi.waitFor(() => expect(vi.mocked(api)).toHaveBeenCalledWith('/admin/maintenance-requests/1/not-damaged',
    expect.objectContaining({ method: 'POST', body: JSON.stringify({ reason: 'Vòi vẫn kín' }) })))
})

const detailReads = () => vi.mocked(api).mock.calls.filter(([p, i]) => p === '/admin/maintenance-requests/1' && !i).length

test('a refused action reloads the ticket so the buttons match its state', async () => {
  actions = ['TAKE', 'NOTE']
  const base = vi.mocked(api).getMockImplementation()!
  vi.mocked(api).mockImplementation(async (path: string, init?: RequestInit) => {
    if (path.endsWith('/take')) throw new ApiErrorResponse(409, 'INVALID_STATE', 'Phiếu đã được người khác nhận', null)
    return base(path, init)
  })
  await render()
  await openDetail()
  const before = detailReads()
  await act(async () => button('Nhận việc')!.click())
  await vi.waitFor(() => expect(detailReads()).toBeGreaterThan(before))
})

test('the note dialog says students can read the note', async () => {
  await render()
  await openDetail()
  await act(async () => button('Ghi chú')!.click())
  await vi.waitFor(() => expect(document.body.textContent).toContain('Sinh viên xem được ghi chú này'))
})

test('the confirm deadline shows only while the ticket waits for the student', async () => {
  vi.mocked(api).mockImplementation(async (path: string) => {
    if (path.startsWith('/admin/maintenance-requests?')) return { items: [request], total: 1, page: 0, size: 20 }
    if (path.startsWith('/admin/maintenance-requests/1')) {
      return { ...detail([]), request: { ...request, status: 'CLOSED', confirmBy: '2026-11-06T09:00:00Z' } }
    }
    return []
  })
  await render()
  await act(async () => (document.querySelector('[data-testid="open-1"]') as HTMLElement).click())
  await vi.waitFor(() => expect(document.body.textContent).toContain('Hoàn tất'))
  expect(document.body.textContent).not.toContain('Hạn sinh viên xác nhận')
})

test('a ticket a room check opened: the reporter is the staff, with the run it came from', async () => {
  const found = { ...request, reporterCode: null, reporterName: 'Cán bộ KTX', checkRunCode: 'KP-000012' }
  vi.mocked(api).mockImplementation(async (path: string) => {
    if (path.startsWith('/admin/maintenance-requests?')) return { items: [found], total: 1, page: 0, size: 20 }
    if (path.startsWith('/admin/maintenance-requests/1')) return { ...detail(['TAKE']), request: found }
    return []
  })
  await render()
  expect(document.body.textContent).toContain('Cán bộ KTX')
  await openDetail()
  expect(document.body.textContent).toContain('KP-000012')
  expect(document.body.textContent).not.toContain('null')
})

const withMe = (buildings: { id: number; code: string }[] | Error) => {
  const base = vi.mocked(api).getMockImplementation()!
  vi.mocked(api).mockImplementation(async (path: string, init?: RequestInit) => {
    if (path === '/admin/staffing/me') {
      if (buildings instanceof Error) throw buildings
      return { buildings }
    }
    return base(path, init)
  })
}
const listCalls = () => vi.mocked(api).mock.calls.map(([p]) => String(p)).filter((p) => p.startsWith('/admin/maintenance-requests?'))
const renderAt = async (url: string) => {
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient()}><MemoryRouter initialEntries={[url]}><App><MaintenancePage /></App></MemoryRouter></QueryClientProvider>))
  await vi.waitFor(() => expect(document.body.textContent).toContain('SC-000001'))
}

test('someone with buildings starts on "Tòa của tôi"', async () => {
  withMe([{ id: 1, code: 'DOM_A' }])
  await renderAt('/maintenance')
  expect(listCalls().every((p) => p.includes('myBuildings=true'))).toBe(true)
  expect(document.body.textContent).toContain('Tòa của tôi')
})

test('nobody\'s buildings, or the list of them failing: every building as before', async () => {
  withMe(new Error('down'))
  await renderAt('/maintenance')
  expect(listCalls().some((p) => p.includes('myBuildings'))).toBe(false)
  expect(document.body.textContent).not.toContain('Tòa của tôi')
})

test('"Phiếu của tôi" comes from the address, and then the list is not narrowed to my buildings', async () => {
  withMe([{ id: 1, code: 'DOM_A' }])
  await renderAt('/maintenance?mine=true')
  expect(listCalls().every((p) => p.includes('mine=true') && !p.includes('myBuildings'))).toBe(true)
  expect((document.querySelector('input[aria-label="Phiếu của tôi"]') as HTMLInputElement).checked).toBe(true)
  expect(document.body.textContent).toContain('Chưa sửa xong')
})

test('an OPEN ticket the shift gave someone says they have not taken it, and the history says how it came', async () => {
  const given = { ...request, status: 'OPEN' as const }
  vi.mocked(api).mockImplementation(async (path: string) => {
    if (path.startsWith('/admin/maintenance-requests?')) return { items: [given], total: 1, page: 0, size: 20 }
    if (path.startsWith('/admin/maintenance-requests/1')) {
      return { ...detail(['TAKE']), request: given,
        events: [{ at: '2026-11-02T14:16:00Z', actorLabel: 'Hệ thống', kind: 'AUTO_ASSIGNED', note: 'quay@campusstay.test' }] }
    }
    return []
  })
  await render()
  await act(async () => (document.querySelector('[data-testid="open-1"]') as HTMLElement).click())
  await vi.waitFor(() => expect(document.body.textContent).toContain('Tự giao theo ca trực'))
  expect(document.body.textContent).toContain('quay@campusstay.test (chưa nhận)')
})
