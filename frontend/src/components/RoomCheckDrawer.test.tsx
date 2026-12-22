// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api } from '../api/client'
import { useAuth } from '../auth/AuthContext'
import { RoomCheckDrawer } from './RoomCheckDrawer'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))
vi.mock('../auth/AuthContext', () => ({ useAuth: vi.fn() }))

const ITEMS = [
  { id: 1, code: 'DESK', name: 'Bàn học', sortOrder: 1, active: true, damagePrice: 300000, scope: 'PERSONAL', category: 'Nội thất', condition: 'OK' },
  { id: 2, code: 'LAMP', name: 'Đèn', sortOrder: 2, active: true, damagePrice: 100000, scope: 'SHARED', category: 'Nội thất', condition: 'OK' },
]
const record = (kind: string) => ({
  id: kind === 'CHECK_IN' ? 1 : 2, bookingId: 9, kind, photoIds: [], note: null, createdAt: '2026-12-11T03:00:00Z',
  submittedByRole: 'STUDENT', autoAccepted: false, itemPhotos: {},
  items: ITEMS.map((i) => ({ code: i.code, name: i.name, condition: 'OK', damagePrice: i.damagePrice })),
})

let root: Root
beforeEach(() => {
  const media = { matches: false, addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {} }
  vi.stubGlobal('matchMedia', () => media)
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  vi.mocked(useAuth).mockReturnValue({ user: { roles: ['DORM_STAFF'] } } as unknown as ReturnType<typeof useAuth>)
  vi.mocked(api).mockImplementation(async (path: string) => {
    if (path === '/admin/bookings/9/inspection-items') return ITEMS
    if (path === '/admin/bookings/9/checkout-review') {
      return {
        booking: { id: 9, status: 'CHECKOUT_PENDING', checkOutDate: '2026-12-31', endDate: '2026-12-31', studentCode: 'SE180001',
          fullName: 'An', buildingCode: 'DOM_A', roomNumber: '101', bedLabel: 'B1', termName: 'Fall2026' },
        checkIn: record('CHECK_IN'), checkOut: record('CHECK_OUT'), review: null,
      }
    }
    if (path === '/admin/bookings/9/checkout-review/preview') throw new Error('stop')
    return []
  })
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
})

const formRow = (code: string) => Array.from(document.querySelectorAll(`tr[data-row-key="${code}"]`)).at(-1)!
const button = (text: string) =>
  Array.from(document.querySelectorAll<HTMLButtonElement>('button')).find((b) => b.textContent?.replace(/\s/g, '') === text.replace(/\s/g, ''))

test('chọn Hỏng cho một món thì hiện ô ảnh của món đó và gửi itemPhotoIds', async () => {
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient()}><App>
      <RoomCheckDrawer bookingId={9} room={{ id: 3, label: 'DOM_A-101' }} onClose={() => {}} />
    </App></QueryClientProvider>))
  await vi.waitFor(() => expect(document.querySelectorAll('tr[data-row-key="DESK"]').length).toBe(3), { timeout: 5000 }) // CI chậm: bảng dựng quá 1 giây
  expect(button('Thêm ảnh')).toBeUndefined()

  const damaged = Array.from(formRow('DESK').querySelectorAll('label')).find((l) => l.textContent === 'Hỏng')!
  await act(async () => damaged.click())
  await vi.waitFor(() => expect(formRow('DESK').textContent).toContain('Thêm ảnh'), { timeout: 5000 }) // CI chậm: bảng dựng quá 1 giây
  expect(formRow('LAMP').textContent).not.toContain('Thêm ảnh')

  await act(async () => button('Tính bảng kê')!.click())
  const sent = vi.mocked(api).mock.calls.find(([p]) => p === '/admin/bookings/9/checkout-review/preview')
  expect(JSON.parse(sent![1]!.body as string)).toHaveProperty('itemPhotoIds', {})
}, 15000)

test('có quyết định buộc rời thì ngăn kiểm phòng khóa lý do và tính được ngay', async () => {
  vi.mocked(api).mockImplementation(async (path: string) => {
    if (path === '/admin/bookings/9/inspection-items') return ITEMS
    if (path === '/admin/bookings/9/checkout-review') {
      return {
        booking: { id: 9, status: 'CHECKOUT_PENDING', checkOutDate: '2026-12-10', endDate: '2026-12-31', studentCode: 'SE180001',
          fullName: 'An', buildingCode: 'DOM_A', roomNumber: '101', bedLabel: 'B1', termName: 'Fall2026',
          terminationReason: 'DISCIPLINE', leaveBy: '2026-12-15' },
        checkIn: record('CHECK_IN'), checkOut: record('CHECK_OUT'), review: null,
      }
    }
    if (path.endsWith('/preview')) throw new Error('stop')
    return []
  })
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient()}><App><RoomCheckDrawer bookingId={9} room={null} onClose={() => {}} /></App></QueryClientProvider>))
  await vi.waitFor(() => expect(document.querySelector('.leave-reason.ant-select-disabled')?.textContent).toContain('Kỷ luật'), { timeout: 5000 })
  const calc = Array.from(document.querySelectorAll<HTMLButtonElement>('button')).find((b) => b.textContent === 'Tính bảng kê')!
  expect(calc.disabled).toBe(false)
  await act(async () => calc.click())
  const sent = vi.mocked(api).mock.calls.filter(([p]) => p === '/admin/bookings/9/checkout-review/preview').at(-1)
  expect(JSON.parse(sent![1]!.body as string).leaveReason).toBe('DISCIPLINE')
}, 15000)
