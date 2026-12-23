// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api, ApiErrorResponse } from '../../api/client'
import type { MaintenanceAction, MaintenanceRequest } from '../../api/types'
import { MaintenanceCard } from './MaintenanceCard'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn(), blobUrl: vi.fn(async () => 'blob:x') }))

const ticket = (id: number, status: MaintenanceRequest['status']): MaintenanceRequest => ({
  id, code: `SC-00000${id}`, roomId: 3, roomLabel: 'DOM_A-101', buildingId: 1, category: 'PLUMBING', urgency: 'NORMAL',
  status, description: 'Vòi rò nước', assigneeId: null, assigneeEmail: null, reporterCode: 'SE180001',
  reporterName: 'Nguyễn Văn A', createdAt: '2026-11-02T14:15:00Z', resolvedAt: null, confirmBy: null,
  assetId: null, assetCode: null, assetName: null, checkRunCode: null,
})

let root: Root
let list: MaintenanceRequest[]
let actions: MaintenanceAction[]
beforeEach(() => {
  const media = { matches: false, addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {} }
  vi.stubGlobal('matchMedia', () => media)
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  list = [ticket(1, 'RESOLVED'), ticket(2, 'CLOSED')]
  actions = ['CONFIRM', 'REOPEN']
  vi.mocked(api).mockImplementation(async (path: string, init?: RequestInit) => {
    if (path === '/me/maintenance-requests' && !init?.method) return list
    if (path === '/me/maintenance-requests') return { request: ticket(3, 'OPEN'), staffMayEnter: false, photoIds: [], events: [], actions: ['CANCEL'] }
    if (path.startsWith('/me/maintenance-requests/1')) {
      return { request: list[0], staffMayEnter: true, photoIds: [], actions,
        events: [{ at: '2026-11-02T14:15:00Z', actorLabel: 'Nguyễn Văn A', kind: 'CREATED', note: null }] }
    }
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

const render = async (living: boolean) => {
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient()}><App><MaintenanceCard living={living} /></App></QueryClientProvider>))
  await vi.waitFor(() => expect(document.body.textContent).toContain('SC-000001'))
}
const button = (text: string) =>
  [...document.querySelectorAll('button')].find((b) => b.textContent?.replace(/\s/g, '') === text.replace(/\s/g, ''))
const setText = async (el: HTMLTextAreaElement, value: string) => {
  const set = Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype, 'value')!.set!
  await act(async () => {
    set.call(el, value)
    el.dispatchEvent(new Event('input', { bubbles: true }))
  })
}
const posts = (suffix: string) => vi.mocked(api).mock.calls.filter(([p, i]) => String(p).endsWith(suffix) && i?.method === 'POST')

test('lists the room tickets with code and status', async () => {
  await render(true)
  expect(document.body.textContent).toContain('Chờ xác nhận')
  expect(document.body.textContent).toContain('Hoàn tất')
})

test('the report form has no photo field, says so, shows open tickets and posts without photos', async () => {
  await render(true)
  await act(async () => button('Báo hư hỏng')!.click())
  await vi.waitFor(() => expect(document.body.textContent).toContain('ứng dụng CampusStay trên điện thoại'))
  expect(document.querySelector('input[type="file"]')).toBeNull()
  expect(document.body.textContent).toContain('Phòng đang có phiếu chưa đóng')

  await act(async () => button('Gửi phiếu')!.click())
  expect(posts('/me/maintenance-requests')).toHaveLength(0)

  await act(async () => (document.querySelector('input[value="ELECTRICAL"]') as HTMLInputElement).click())
  await setText(document.querySelector('textarea[aria-label="Mô tả hư hỏng"]') as HTMLTextAreaElement, 'Đèn chập chờn')
  await act(async () => button('Gửi phiếu')!.click())
  await vi.waitFor(() => expect(posts('/me/maintenance-requests')).toHaveLength(1))
  expect(JSON.parse(posts('/me/maintenance-requests')[0][1]!.body as string)).toEqual({
    category: 'ELECTRICAL', description: 'Đèn chập chờn', urgency: 'NORMAL', staffMayEnter: false, photoIds: [],
  })
})

const openReport = async () => {
  await render(true)
  await act(async () => button('Báo hư hỏng')!.click())
  await vi.waitFor(() => expect(document.querySelector('input[value="ELECTRICAL"]')).toBeTruthy())
}
const pickCategory = (value: string) => act(async () => (document.querySelector(`input[value="${value}"]`) as HTMLInputElement).click())
const sendReport = async () => {
  await setText(document.querySelector('textarea[aria-label="Mô tả hư hỏng"]') as HTMLTextAreaElement, 'Quạt không quay')
  await act(async () => button('Gửi phiếu')!.click())
  await vi.waitFor(() => expect(posts('/me/maintenance-requests')).toHaveLength(1))
  return JSON.parse(posts('/me/maintenance-requests')[0][1]!.body as string)
}
const withAssets = (answer: () => unknown) => {
  const base = vi.mocked(api).getMockImplementation()!
  vi.mocked(api).mockImplementation(async (path: string, init?: RequestInit) => (path === '/me/assets' ? answer() : base(path, init)))
}

const pickFan = async () => {
  withAssets(() => [
    { id: 12, code: 'TS-000012', name: 'Bàn học', scope: 'PERSONAL', condition: 'OK', requestCategory: 'FURNITURE' },
    { id: 13, code: 'TS-000013', name: 'Quạt', scope: 'SHARED', condition: 'OK', requestCategory: 'ELECTRICAL' },
  ])
  await openReport()
  await pickCategory('PLUMBING')
  const select = await vi.waitFor(() => {
    const s = document.querySelector('[aria-label="Món bị hỏng"]')?.closest('.ant-select')
    expect(s).toBeTruthy()
    return s as HTMLElement
  })
  await act(async () => { select.dispatchEvent(new MouseEvent('mousedown', { bubbles: true })) })
  const option = await vi.waitFor(() => {
    const o = [...document.querySelectorAll<HTMLElement>('.ant-select-item-option')].find((e) => e.textContent === 'Quạt (đồ chung)')
    expect(o).toBeTruthy()
    return o!
  })
  await act(async () => option.click())
}

test('naming the broken thing of their bed or room sets the type', async () => {
  await pickFan()
  expect(await sendReport()).toMatchObject({ assetId: 13, category: 'ELECTRICAL' })
})

test('the type set by the thing can still be changed', async () => {
  await pickFan()
  await pickCategory('OTHER')
  expect(await sendReport()).toMatchObject({ assetId: 13, category: 'OTHER' })
})

test('without the list of things the report can still be sent', async () => {
  withAssets(() => { throw new ApiErrorResponse(500, 'INTERNAL', 'Lỗi', null) })
  await openReport()
  expect(document.querySelector('[aria-label="Món bị hỏng"]')).toBeNull()
  await pickCategory('ELECTRICAL')
  expect(await sendReport()).not.toHaveProperty('assetId')
})

test('the ticket names its thing', async () => {
  list = [{ ...ticket(1, 'OPEN'), assetId: 13, assetCode: 'TS-000013', assetName: 'Quạt' }]
  await render(true)
  await act(async () => (document.querySelector('[data-testid="ticket-1"]') as HTMLElement).click())
  await vi.waitFor(() => expect(document.body.textContent).toContain('Quạt · TS-000013'))
})

test('a fixed ticket offers confirm and not-fixed; not-fixed needs a reason', async () => {
  await render(true)
  await act(async () => (document.querySelector('[data-testid="ticket-1"]') as HTMLElement).click())
  await vi.waitFor(() => expect(button('Đã sửa xong')).toBeTruthy())
  expect(button('Chưa sửa xong')).toBeTruthy()

  await act(async () => button('Chưa sửa xong')!.click())
  const reason = await vi.waitFor(() => {
    const t = document.querySelector('textarea[aria-label="Điều chưa ổn"]') as HTMLTextAreaElement | null
    expect(t).toBeTruthy()
    return t!
  })
  await act(async () => button('Gửi')!.click())
  expect(posts('/reopen')).toHaveLength(0)
  await setText(reason, 'Vẫn rò')
  await act(async () => button('Gửi')!.click())
  await vi.waitFor(() => expect(posts('/me/maintenance-requests/1/reopen')).toHaveLength(1))
})

test('a student who left sees history but cannot report', async () => {
  await render(false)
  expect(button('Báo hư hỏng')).toBeUndefined()
})

test('cancelling asks first and posts only after the student agrees', async () => {
  list = [ticket(1, 'OPEN')]
  actions = ['CANCEL']
  await render(true)
  await act(async () => (document.querySelector('[data-testid="ticket-1"]') as HTMLElement).click())
  await vi.waitFor(() => expect(button('Hủy phiếu')).toBeTruthy())
  await act(async () => button('Hủy phiếu')!.click())
  await vi.waitFor(() => expect(document.body.textContent).toContain('Hủy phiếu SC-000001?'))
  expect(posts('/cancel')).toHaveLength(0)
  await act(async () => button('Đồng ý hủy')!.click())
  await vi.waitFor(() => expect(posts('/me/maintenance-requests/1/cancel')).toHaveLength(1))
})

test('a refused confirm reloads the ticket (it may have closed meanwhile)', async () => {
  const base = vi.mocked(api).getMockImplementation()!
  vi.mocked(api).mockImplementation(async (path: string, init?: RequestInit) => {
    if (path.endsWith('/confirm')) throw new ApiErrorResponse(409, 'INVALID_STATE', 'Phiếu đã đóng', null)
    return base(path, init)
  })
  await render(true)
  await act(async () => (document.querySelector('[data-testid="ticket-1"]') as HTMLElement).click())
  await vi.waitFor(() => expect(button('Đã sửa xong')).toBeTruthy())
  const reads = () => vi.mocked(api).mock.calls.filter(([p, i]) => p === '/me/maintenance-requests/1' && !i).length
  const before = reads()
  await act(async () => button('Đã sửa xong')!.click())
  await vi.waitFor(() => expect(reads()).toBeGreaterThan(before))
})
