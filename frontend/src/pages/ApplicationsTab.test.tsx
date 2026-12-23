// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api } from '../api/client'
import type { Application } from '../api/types'
import { ApplicationsTab } from './ApplicationsTab'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))
vi.mock('../auth/AuthContext', () => ({ useAuth: () => ({ user: { roles: ['DORM_MANAGER'] } }) }))

const APP = {
  id: 1, studentId: 1, studentCode: 'SE200035', fullName: 'Phạm Minh Đức', gender: 'MALE', termId: 2, termName: 'Spring2027',
  type: 'NEW', roomTypeId: 1, roomTypeCode: 'R6', roomTypeName: 'Phòng 6 người', price: 2000000, bedLabel: null,
  status: 'PENDING_PAYMENT', holdExpiresAt: '2026-11-06T03:00:00Z', paidAt: null, createdAt: '2026-11-06T01:00:00Z',
  groupCode: null, cancelReason: null, cancelledAt: null, note: null, group: null,
} as unknown as Application

let root: Root
beforeEach(() => {
  const media = { matches: true, addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {} }
  vi.stubGlobal('matchMedia', () => media)
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
})

test('dòng 20: ngăn chi tiết theo dữ liệu mới sau khi danh sách tải lại', async () => {
  let app = APP
  vi.mocked(api).mockImplementation(async (path: string) => (path.includes('/applications') ? { items: [app], total: 1 } : []))
  const client = new QueryClient()
  await act(async () => root.render(
    <QueryClientProvider client={client}><App><ApplicationsTab termId={2} /></App></QueryClientProvider>))
  await vi.waitFor(() => expect(document.querySelector('.ant-table-row')).not.toBeNull())
  await act(async () => (document.querySelector('.ant-table-row td') as HTMLElement).click())
  const drawer = () => document.querySelector('.ant-drawer-body')?.textContent ?? ''
  await vi.waitFor(() => expect(drawer()).toContain('chờ thanh toán'))

  app = { ...APP, status: 'CANCELLED', cancelledAt: '2026-11-06T02:00:00Z', cancelReason: 'Sinh viên xin rút' } as Application
  await act(async () => client.invalidateQueries({ queryKey: ['terms', 2] }))
  await vi.waitFor(() => expect(drawer()).toContain('Sinh viên xin rút'))
  expect(drawer()).not.toContain('chờ thanh toán')
})

test('đơn đã trả tiền, đang chờ xếp thì xếp tay được; đơn chờ thanh toán thì không', async () => {
  let app = APP
  vi.mocked(api).mockImplementation(async (path: string) => {
    if (path.includes('/assignable-beds')) return [{ bedSpaceId: 9, label: 'DOM_B-102 / B2', occupants: 2 }]
    return path.includes('/applications?') ? { items: [app], total: 1 } : []
  })
  const client = new QueryClient()
  await act(async () => root.render(
    <QueryClientProvider client={client}><App><ApplicationsTab termId={2} /></App></QueryClientProvider>))
  const button = () => [...document.querySelectorAll('.ant-table-row button')].find((b) => b.textContent === 'Xếp tay') as HTMLElement | undefined
  await vi.waitFor(() => expect(document.querySelector('.ant-table-row')).not.toBeNull())
  expect(button()).toBeUndefined()

  app = { ...APP, status: 'PAID_WAITING_ALLOCATION' } as Application
  await act(async () => client.invalidateQueries({ queryKey: ['terms', 2] }))
  await vi.waitFor(() => expect(button()).toBeDefined())
  await act(async () => button()!.click())
  await vi.waitFor(() => expect(document.querySelector('.ant-modal')?.textContent).toContain('Xếp tay: Phạm Minh Đức (SE200035)'))
  expect(vi.mocked(api)).toHaveBeenCalledWith('/admin/applications/1/assignable-beds')
})
