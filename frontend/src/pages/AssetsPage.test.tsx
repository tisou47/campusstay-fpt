// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act, useState, type ReactNode } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api, ApiErrorResponse } from '../api/client'
import type { Room, RoomAsset, RoomType } from '../api/types'
import { useAuth } from '../auth/AuthContext'
import { InspectionForm, emptyInspection, recordBody, type InspectionValue } from '../components/InspectionForm'
import { RoomAssetsDrawer } from '../components/RoomAssetsDrawer'
import { RoomTypeItemsModal } from '../components/RoomTypeItemsModal'
import { useApiError } from '../lib/useApiError'
import { AssetsPage } from './AssetsPage'
import { RoomTypesPage } from './RoomTypesPage'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))
vi.mock('../auth/AuthContext', () => ({ useAuth: vi.fn() }))

const desk: RoomAsset = {
  id: 12, code: 'TS-000012', roomId: 3, roomLabel: 'DOM_A-101', bedLabel: 'B1', itemId: 1, itemCode: 'DESK', itemName: 'Bàn học',
  category: 'Nội thất', scope: 'PERSONAL', condition: 'DAMAGED', openRequestId: 7, openRequestCode: 'SC-000007', createdAt: '2026-12-01T03:00:00Z',
}
const fan: RoomAsset = {
  ...desk, id: 13, code: 'TS-000013', bedLabel: null, itemId: 2, itemCode: 'FAN', itemName: 'Quạt', category: 'Thiết bị', scope: 'SHARED',
  condition: 'OK', openRequestId: null, openRequestCode: null,
}
const catalog = [
  { id: 1, code: 'DESK', name: 'Bàn học', sortOrder: 1, active: true, damagePrice: 600000, scope: 'PERSONAL', category: 'Nội thất' },
  { id: 2, code: 'FAN', name: 'Quạt', sortOrder: 2, active: true, damagePrice: 400000, scope: 'SHARED', category: 'Thiết bị' },
  { id: 3, code: 'AIR_CON', name: 'Điều hòa', sortOrder: 3, active: true, damagePrice: 8000000, scope: 'SHARED', category: 'Thiết bị' },
]
const line = (i: (typeof catalog)[number], condition = 'OK') =>
  ({ assetId: i.id + 10, code: i.code, name: i.name, category: i.category, scope: i.scope, damagePrice: i.damagePrice, condition })
const room = { id: 3, displayName: 'DOM_A-101', beds: [{ id: 31, label: 'B1' }, { id: 32, label: 'B2' }] } as unknown as Room
const fanType = { id: 5, code: 'R8_FAN', name: 'Phòng 8 quạt', capacity: 8, hasAirConditioner: false, roomCount: 12 } as unknown as RoomType

let root: Root
let base: (path: string, init?: RequestInit) => Promise<unknown>
beforeEach(() => {
  const media = { matches: false, addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {} }
  vi.stubGlobal('matchMedia', () => media)
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  base = async (path, init) => {
    if (path.startsWith('/admin/assets?')) return { items: [desk, fan], total: 2, page: 0, size: 20 }
    if (path === '/admin/assets/12/events') {
      return [
        { at: '2026-12-01T03:00:00Z', actorLabel: 'Hệ thống', kind: 'ADDED', fromCondition: null, toCondition: 'OK', source: 'MANUAL', sourceId: null, note: 'Lập sổ ban đầu' },
        { at: '2026-12-02T03:00:00Z', actorLabel: 'Trần An', kind: 'CONDITION', fromCondition: 'OK', toCondition: 'DAMAGED', source: 'INSPECTION', sourceId: 4, note: null },
      ]
    }
    if (path === '/admin/assets/12/condition') return { ...desk, condition: 'OK' }
    if (path === '/admin/buildings') return [{ id: 1, code: 'DOM_A', name: 'Tòa A' }]
    if (path === '/admin/inspection-items') return catalog
    if (path === '/admin/rooms/3/assets') return init?.method === 'POST' ? fan : [desk, fan]
    if (path === '/admin/room-types/5/items') return init?.method === 'PUT' ? undefined : [1, 3]
    if (path === '/admin/room-types/6/items') return [1, 2]
    if (path === '/admin/room-types/5/items/apply') return { added: 12 }
    if (path === '/admin/room-types') return init?.method === 'POST' ? { ...fanType, id: 6, code: 'NEW', roomCount: 0 } : [fanType]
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
const render = async (node: ReactNode, role = 'DORM_MANAGER') => {
  vi.mocked(useAuth).mockReturnValue({ user: { roles: [role] } } as unknown as ReturnType<typeof useAuth>)
  await act(async () => root.render(<QueryClientProvider client={new QueryClient()}><MemoryRouter><App>{node}</App></MemoryRouter></QueryClientProvider>))
}
const see = (t: string) => vi.waitFor(() => expect(text()).toContain(t), { timeout: 5000 })
const squash = (s?: string | null) => s?.replace(/\s/g, '')
const button = (label: string) => [...document.querySelectorAll('button')].filter((b) => squash(b.textContent) === squash(label)).at(-1)
const click = async (label: string) => {
  const b = await vi.waitFor(() => { expect(button(label)?.disabled).toBe(false); return button(label)! })
  await act(async () => b.click())
}
const type = (label: string, value: string) => act(async () => {
  const el = document.querySelector(`[aria-label="${label}"]`) as HTMLTextAreaElement
  Object.getOwnPropertyDescriptor(Object.getPrototypeOf(el), 'value')!.set!.call(el, value)
  el.dispatchEvent(new Event('input', { bubbles: true }))
})
const select = (label: string) => document.querySelector(`[aria-label="${label}"]`)?.closest('.ant-select') as HTMLElement | undefined
const choose = async (label: string, option: string) => {
  await act(async () => { select(label)!.dispatchEvent(new MouseEvent('mousedown', { bubbles: true })) })
  const item = await vi.waitFor(() => {
    const o = [...document.querySelectorAll<HTMLElement>('.ant-select-item-option')].filter((e) => e.textContent === option).at(-1)
    expect(o).toBeTruthy()
    return o!
  })
  await act(async () => item.click())
}
const sent = (path: string, method = 'POST') =>
  vi.mocked(api).mock.calls.filter(([p, i]) => p === path && i?.method === method).map(([, i]) => i!.body && JSON.parse(i!.body as string))
const open = (id: number) => act(async () => (document.querySelector(`[data-testid="open-${id}"]`) as HTMLElement).click())

test('bảng hiện mã, món, vị trí, tình trạng, phiếu đang mở; ba bộ lọc gửi lên máy chủ', async () => {
  await render(<AssetsPage />)
  await see('TS-000012')
  for (const t of ['Bàn học', 'DOM_A-101', 'B1', 'Hỏng', 'SC-000007', 'Quạt', 'Chung', 'Tốt']) expect(text()).toContain(t)
  await choose('Tòa', 'DOM_A')
  await choose('Món', 'Quạt')
  await choose('Tình trạng', 'Hỏng')
  await vi.waitFor(() => {
    const last = String(vi.mocked(api).mock.calls.filter(([p]) => String(p).startsWith('/admin/assets?')).at(-1)![0])
    for (const q of ['buildingId=1', 'itemId=2', 'condition=DAMAGED']) expect(last).toContain(q)
  })
}, 15000)

test('nhân viên xem lịch sử và đổi tình trạng khi có lý do, không bỏ món được', async () => {
  await render(<AssetsPage />, 'DORM_STAFF')
  await see('TS-000012')
  await open(12)
  await see('Lập sổ ban đầu')
  expect(text()).toContain('Tốt → Hỏng')
  expect(text()).toContain('Biên bản')
  expect(button('Bỏ món')).toBeUndefined()
  await click('Đổi tình trạng')
  await choose('Tình trạng mới', 'Tốt')
  await type('Lý do', '  ab  ')
  await click('Lưu')
  await see('Lý do phải dài 5–500 ký tự')
  expect(sent('/admin/assets/12/condition')).toHaveLength(0)
  await type('Lý do', 'Đã thay mặt bàn')
  await click('Lưu')
  await vi.waitFor(() => expect(sent('/admin/assets/12/condition')).toEqual([{ condition: 'OK', reason: 'Đã thay mặt bàn' }]))
  await see('Đã đổi tình trạng')
}, 15000)

test('quản lý bỏ món; máy chủ từ chối thì báo lỗi và giữ lý do đã nhập', async () => {
  vi.mocked(api).mockImplementation((async (p: string, i?: RequestInit) => {
    if (p === '/admin/assets/12/remove') throw new ApiErrorResponse(409, 'ASSET_REMOVED', 'Món này đã bỏ khỏi phòng, hãy tải lại', null)
    return base(p, i)
  }) as typeof api)
  await render(<AssetsPage />)
  await see('TS-000012')
  await open(12)
  await click('Bỏ món')
  await type('Lý do', 'Chuyển về kho')
  await click('Bỏ khỏi phòng')
  await see('Món này đã bỏ khỏi phòng, hãy tải lại')
  expect((document.querySelector('[aria-label="Lý do"]') as HTMLTextAreaElement).value).toBe('Chuyển về kho')
}, 15000)

test('món của phòng: đồ riêng phải chọn giường, đồ chung thì không; nhân viên không thêm được', async () => {
  await render(<RoomAssetsDrawer room={room} onClose={() => {}} />)
  await see('TS-000013')
  await click('Thêm món')
  await choose('Món', 'Bàn học')
  expect(select('Giường')).toBeTruthy()
  await click('Thêm')
  await see('Chọn giường')
  await choose('Giường', 'B2')
  await click('Thêm')
  await vi.waitFor(() => expect(sent('/admin/rooms/3/assets')).toEqual([{ itemId: 1, bedSpaceId: 32 }]))
  await click('Thêm món')
  await choose('Món', 'Quạt')
  expect(select('Giường')).toBeUndefined()
  await click('Thêm')
  await vi.waitFor(() => expect(sent('/admin/rooms/3/assets').at(-1)).toEqual({ itemId: 2 }))
}, 15000)

test('món của phòng: nhân viên không có nút Thêm món', async () => {
  await render(<RoomAssetsDrawer room={room} onClose={() => {}} />, 'DORM_STAFF')
  await see('TS-000013')
  expect(button('Thêm món')).toBeUndefined()
})

test('món của loại phòng: tick sẵn, lưu rồi mới bổ sung, hỏi lại và báo số món', async () => {
  await render(<RoomTypeItemsModal type={fanType} onClose={() => {}} />)
  await see('Điều hòa')
  const box = (name: string) => [...document.querySelectorAll('label')].find((l) => l.textContent === name)!.querySelector('input')!
  await vi.waitFor(() => expect(box('Điều hòa').checked).toBe(true))
  expect(box('Quạt').checked).toBe(false)
  await act(async () => box('Điều hòa').click())
  await act(async () => box('Quạt').click())
  expect(button('Bổ sung vào phòng đang có')!.disabled).toBe(true)
  await click('Lưu')
  await vi.waitFor(() => expect(sent('/admin/room-types/5/items', 'PUT')).toEqual([{ itemIds: [1, 2] }]))
  vi.mocked(api).mockImplementation((async (p: string, i?: RequestInit) =>
    p === '/admin/room-types/5/items' && !i ? [1, 2] : base(p, i)) as typeof api)
  await click('Bổ sung vào phòng đang có')
  await see('12 phòng')
  expect(sent('/admin/room-types/5/items/apply')).toHaveLength(0)
  await click('Bổ sung')
  await see('Đã thêm 12 món')
}, 15000)

test('tạo loại phòng xong thì hộp chọn món mở', async () => {
  await render(<RoomTypesPage />)
  await see('R8_FAN')
  await click('Thêm loại phòng')
  const input = async (id: string, v: string) => act(async () => {
    const el = document.querySelector(`#${id}`) as HTMLInputElement
    Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')!.set!.call(el, v)
    el.dispatchEvent(new Event('input', { bubbles: true }))
  })
  await input('code', 'NEW')
  await input('name', 'Loại mới')
  await click('Lưu')
  await see('Tài sản của loại phòng NEW')
  expect(button('Bổ sung vào phòng đang có')).toBeUndefined() // no room of this type yet
}, 15000)

function Form({ bed, start = emptyInspection }: { bed?: number; start?: InspectionValue }) {
  const [value, setValue] = useState(start)
  const onError = useApiError()
  return (
    <>
      <InspectionForm bookingId={9} bedSpaceId={bed} value={value} onChange={setValue} />
      <button onClick={() => api('/send', { method: 'POST', body: JSON.stringify(recordBody(value)) }).catch(onError)}>Gửi</button>
    </>
  )
}

test('biên bản chỉ có món của lượt ở, món sổ ghi hỏng có nhãn, món không còn thì không gửi', async () => {
  let lines = [line(catalog[0], 'DAMAGED')]
  vi.mocked(api).mockImplementation((async (p: string, i?: RequestInit) => {
    if (p === '/admin/bookings/9/inspection-items') return lines
    if (p === '/send') {
      lines = [line(catalog[0], 'DAMAGED'), line(catalog[1])]
      throw new ApiErrorResponse(422, 'MISSING_ITEMS', 'Biên bản còn thiếu 1 mục', { missing: ['FAN'] })
    }
    return base(p, i)
  }) as typeof api)
  await render(<Form start={{ ...emptyInspection, conditions: { DESK: 'DAMAGED', AIR_CON: 'OK' } }} />)
  await see('Sổ: Hỏng')
  expect(text()).not.toContain('Điều hòa')
  await click('Gửi')
  expect(sent('/send')[0].items).toEqual([{ code: 'DESK', condition: 'DAMAGED' }])
  await see('Biên bản còn thiếu 1 mục')
  await see('Quạt') // reloaded: the manager added a fan meanwhile
  await click('Gửi')
  expect(sent('/send')[1].items).toEqual([{ code: 'DESK', condition: 'DAMAGED' }]) // what was ticked stays
}, 15000)

test('biên bản khi chuyển phòng tải theo giường mới', async () => {
  vi.mocked(api).mockImplementation((async (p: string) => (p === '/admin/bookings/9/inspection-items?bedSpaceId=77' ? [line(catalog[1])] : [])) as typeof api)
  await render(<Form bed={77} />)
  await see('Quạt')
})
