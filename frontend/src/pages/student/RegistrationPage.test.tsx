// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api } from '../../api/client'
import type { Application, Registration } from '../../api/types'
import { RegistrationPage } from './RegistrationPage'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))

const LOW = 'Điểm uy tín của bạn là 45, dưới mức tối thiểu 50 để đăng ký ở KTX.'

const REG: Registration = {
  now: '2026-11-03T01:00:00Z',
  term: {
    id: 2, season: 'SPRING', year: 2027, code: 'SPRING_2027', name: 'Spring2027', startDate: '2027-01-04', endDate: '2027-04-30',
    renewalOpenAt: '2026-11-01T01:00:00Z', renewalCloseAt: '2026-11-05T10:00:00Z',
    registrationOpenAt: '2026-11-05T11:00:00Z', registrationCloseAt: '2026-12-20T10:00:00Z', status: 'OPEN',
  },
  phase: 'RENEWAL', phaseClosesAt: '2026-11-05T10:00:00Z', nextOpensAt: '2026-11-05T11:00:00Z', eligible: true,
  renewal: { eligible: true, bedLabel: 'DOM_B-102 / B1', roomTypeId: 1, roomTypeName: 'Phòng 4 người', price: 2500000, reason: null },
  roomTypes: [], current: null, surveyDone: true, creditScore: 45, creditMinToRegister: 50,
}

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

async function render(reg: Registration) {
  vi.mocked(api).mockImplementation(async (path: string) => (path === '/me/registration' ? reg : []))
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient()}><App><MemoryRouter><RegistrationPage /></MemoryRouter></App></QueryClientProvider>))
  await vi.waitFor(() => expect(document.body.textContent).toContain('Spring2027'))
}

const button = (text: string) =>
  Array.from(document.querySelectorAll<HTMLButtonElement>('button')).find((b) => b.textContent?.replace(/\s/g, '') === text.replace(/\s/g, ''))

test('điểm thấp: báo lý do và khóa Gia hạn', async () => {
  await render(REG)
  expect(document.querySelector('.ant-alert-error')?.textContent).toContain(LOW)
  expect(button('Gia hạn')!.disabled).toBe(true)
})

test('đã có đơn thì không báo điểm thấp', async () => {
  const current = {
    id: 1, studentId: 1, studentCode: 'IA170012', fullName: 'Lê Thị Quỳnh', gender: 'FEMALE', termId: 2, termName: 'Spring2027',
    type: 'RENEWAL', roomTypeId: 1, roomTypeCode: 'R4', roomTypeName: 'Phòng 4 người', price: 2500000, bedLabel: 'DOM_B-102 / B1',
    status: 'PAID_WAITING_ALLOCATION', holdExpiresAt: null, paidAt: '2026-11-02T01:00:00Z', createdAt: '2026-11-02T01:00:00Z',
    groupCode: null, cancelReason: null, cancelledAt: null, note: null, group: null,
  } as unknown as Application
  await render({ ...REG, current })
  expect(document.body.textContent).not.toContain(LOW)
})

test('điểm đủ thì không báo', async () => {
  await render({ ...REG, creditScore: 50 })
  expect(document.body.textContent).not.toContain('Điểm uy tín của bạn')
  expect(button('Gia hạn')!.disabled).toBe(false)
})
