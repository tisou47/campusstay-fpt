// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api, ApiErrorResponse } from '../api/client'
import type { CheckLine, CheckRoom, CheckRun, CheckSchedule } from '../api/types'
import { useAuth } from '../auth/AuthContext'
import { RoomCheckRunPage } from './RoomCheckRunPage'
import { RoomChecksPage } from './RoomChecksPage'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))
vi.mock('../auth/AuthContext', () => ({ useAuth: vi.fn() }))

const run: CheckRun = {
  id: 12, code: 'KP-000012', scheduleId: 4, scheduleName: 'Kiểm tra tháng 12', buildingCode: 'DOM_A', startsOn: '2026-12-01',
  dueOn: '2026-12-05', status: 'OPEN', overdue: true, followUpOfCode: null, rooms: 20, done: 14, unreachable: 2, broken: 3,
}
const weekly: CheckSchedule = {
  id: 4, name: 'Kiểm tra tháng 12', buildingId: 1, buildingCode: 'DOM_A', scope: 'OCCUPIED', repeat: 'WEEKLY', firstOn: '2026-12-01',
  nextOn: '2026-12-15', days: 5, status: 'ACTIVE', openRunId: 12, openRunCode: 'KP-000012',
}
const waiting: CheckSchedule = { ...weekly, id: 5, name: 'Đầu kỳ', repeat: 'TERMLY', nextOn: null, openRunId: null, openRunCode: null }
const paused: CheckSchedule = { ...waiting, id: 6, name: 'Đã lỡ ngày', repeat: 'WEEKLY', nextOn: '2026-12-05', status: 'PAUSED' }
const room = (id: number, status: CheckRoom['status'], broken = 0): CheckRoom =>
  ({ roomId: id, roomLabel: `DOM_A-${id}`, floor: 1, status, broken, checkedAt: status === 'PENDING' ? null : '2026-12-02T03:00:00Z', checkedBy: status === 'PENDING' ? null : 'quay@fpt.edu.vn' })
const line = (assetId: number, itemName: string, bedLabel: string | null, extra: Partial<CheckLine> = {}): CheckLine =>
  ({ assetId, assetCode: `TS-${String(assetId).padStart(6, '0')}`, itemName, bedLabel, before: 'OK', condition: 'OK', note: null, requestId: null, requestCode: null, ...extra })

let lines: CheckLine[]
let theRun: CheckRun
let root: Root
let base: (path: string, init?: RequestInit) => Promise<unknown>
beforeEach(() => {
  const media = { matches: false, addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {} }
  vi.stubGlobal('matchMedia', () => media)
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  lines = [
    line(1, 'Bàn học', 'B1'), line(2, 'Bàn học', 'B2'),
    line(3, 'Quạt', null, { before: 'DAMAGED', condition: 'DAMAGED', requestId: 7, requestCode: 'SC-000007' }),
  ]
  theRun = run
  base = async (path, init) => {
    if (path === '/clock') return { now: '2026-12-09T03:00:00Z', zone: 'Asia/Ho_Chi_Minh', offsetSeconds: 0, demo: false }
    if (path === '/admin/buildings') return [{ id: 1, code: 'DOM_A', name: 'Tòa A' }]
    if (path.startsWith('/admin/check-runs?')) return { items: [run], total: 1, page: 0, size: 20 }
    if (path === '/admin/check-schedules') return init?.method === 'POST' ? weekly : [weekly, waiting, paused]
    if (path.startsWith('/admin/check-schedules/')) return weekly
    if (path === '/admin/check-runs/12') return { run: theRun, rooms: [room(101, 'DONE', 1), room(102, 'PENDING'), room(103, 'UNREACHABLE')] }
    if (path === '/admin/check-runs/12/rooms/102') {
      if (init?.method !== 'PUT') return { room: room(102, 'PENDING'), lines, note: null, photoIds: [] }
      return { room: room(102, 'DONE', 1), lines: lines.map((l) => (l.assetId === 1 ? { ...l, condition: 'DAMAGED', requestId: 9, requestCode: 'SC-000009' } : l)), note: null, photoIds: [] }
    }
    if (path === '/admin/check-runs/12/rooms/102/unreachable') return { room: room(102, 'UNREACHABLE'), lines, note: null, photoIds: [] }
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
const render = async (path: string, role = 'DORM_MANAGER') => {
  vi.mocked(useAuth).mockReturnValue({ user: { roles: [role] } } as unknown as ReturnType<typeof useAuth>)
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter initialEntries={[path]}><App>
        <Routes>
          <Route path="/room-checks" element={<RoomChecksPage />} />
          <Route path="/room-checks/:id" element={<RoomCheckRunPage />} />
        </Routes>
      </App></MemoryRouter>
    </QueryClientProvider>,
  ))
}
const see = (t: string) => vi.waitFor(() => expect(text()).toContain(t), { timeout: 5000 })
const squash = (s?: string | null) => s?.replace(/\s/g, '')
const button = (label: string) => [...document.querySelectorAll('button')].filter((b) => squash(b.textContent) === squash(label)).at(-1)
const click = async (label: string) => {
  const b = await vi.waitFor(() => { expect(button(label)?.disabled).toBe(false); return button(label)! })
  await act(async () => b.click())
}
const field = (label: string) => document.querySelector(`[aria-label="${label}"]`) as HTMLElement | null
const type = (label: string, value: string) => act(async () => {
  const el = field(label) as HTMLInputElement
  Object.getOwnPropertyDescriptor(Object.getPrototypeOf(el), 'value')!.set!.call(el, value)
  el.dispatchEvent(new Event('input', { bubbles: true }))
})
/** Clicks "Hỏng" (or another word) in the condition choice of one thing. */
const mark = (thing: string, condition: string) => act(async () => {
  const radio = [...field(`Tình trạng ${thing}`)!.querySelectorAll('label')].find((l) => l.textContent === condition)!
  radio.querySelector('input')!.click()
})
const picked = (thing: string) => field(`Tình trạng ${thing}`)?.querySelector('.ant-radio-button-wrapper-checked')?.textContent
const sent = (path: string, method = 'POST') =>
  vi.mocked(api).mock.calls.filter(([p, i]) => p === path && i?.method === method).map(([, i]) => i!.body && JSON.parse(i!.body as string))
const openRoom = async (id: number) => {
  await see(`DOM_A-${id}`)
  await act(async () => (document.querySelector(`[data-testid="room-${id}"]`) as HTMLElement).click())
  await see('TS-000001')
}

test('đợt kiểm: tiến độ, món hỏng, quá hạn; mã dẫn tới trang đợt', async () => {
  await render('/room-checks', 'DORM_STAFF')
  await see('KP-000012')
  for (const t of ['Kiểm tra tháng 12', 'DOM_A', '14/20', 'Quá hạn', '01/12/2026 – 05/12/2026']) expect(text()).toContain(t)
  await click('KP-000012')
  await see('DOM_A-102')
})

test('lịch: cán bộ chỉ xem, không có nút tạo, sửa, tạm dừng', async () => {
  await render('/room-checks?tab=schedules', 'DORM_STAFF')
  await see('Đầu kỳ')
  expect(text()).toContain('Chờ kỳ sau')
  expect(text()).toContain('15/12/2026')
  for (const b of ['Tạo lịch', 'Sửa', 'Tạm dừng', 'Chạy lại']) expect(button(b)).toBeUndefined()
})

test('quản lý sửa lịch: thân gửi giữ ngày bắt đầu cũ; tạm dừng', async () => {
  await render('/room-checks?tab=schedules')
  await see('Đầu kỳ')
  await act(async () => (document.querySelector('[data-testid="edit-4"]') as HTMLElement).click())
  await see('Sửa lịch kiểm tra')
  await type('Tên lịch', 'Kiểm tra cuối tuần')
  await click('Lưu')
  await vi.waitFor(() => expect(sent('/admin/check-schedules/4', 'PUT')).toEqual([
    { name: 'Kiểm tra cuối tuần', buildingId: 1, scope: 'OCCUPIED', repeat: 'WEEKLY', startOn: '2026-12-01', days: 5 },
  ]))
  await act(async () => (document.querySelector('[data-testid="toggle-4"]') as HTMLElement).click())
  await vi.waitFor(() => expect(sent('/admin/check-schedules/4/pause')).toHaveLength(1))
}, 15000)

test('tạo lịch: hôm nay và trước đó không chọn được, thiếu ngày thì không gửi', async () => {
  await render('/room-checks?tab=schedules')
  await see('Đầu kỳ')
  await click('Tạo lịch')
  await see('Tạo lịch kiểm tra')
  await act(async () => { document.querySelector('.ant-picker')!.dispatchEvent(new MouseEvent('mousedown', { bubbles: true })); (document.querySelector('.ant-picker input') as HTMLElement).focus(); (document.querySelector('.ant-picker input') as HTMLElement).click() })
  const day = (d: string) => document.querySelector(`.ant-picker-cell[title="${d}"]`)
  await vi.waitFor(() => expect(day('2026-12-10')).toBeTruthy())
  expect(day('2026-12-09')!.className).toContain('ant-picker-cell-disabled')
  expect(day('2026-12-10')!.className).not.toContain('ant-picker-cell-disabled')
  await click('Lưu')
  await see('Chọn ngày bắt đầu')
  expect(sent('/admin/check-schedules')).toHaveLength(0)
}, 15000)

test('chạy lại lịch đã qua ngày thì hỏi ngày mới', async () => {
  await render('/room-checks?tab=schedules')
  await see('Đã lỡ ngày')
  await act(async () => (document.querySelector('[data-testid="toggle-6"]') as HTMLElement).click())
  await see('Ngày mở đợt đã qua')
  expect(sent('/admin/check-schedules/6/resume')).toHaveLength(0)
})

test('trang đợt: lọc phòng; gửi khi còn phòng thì hỏi, nói rõ số phòng và đợt bù', async () => {
  vi.mocked(api).mockImplementation((async (p: string, i?: RequestInit) => {
    if (p === '/admin/check-runs/12/submit') {
      if (JSON.parse(i!.body as string).confirmed) return { run: { ...run, status: 'SUBMITTED' }, followUpId: 13 }
      throw new ApiErrorResponse(409, 'ROOMS_LEFT', 'Còn 6 phòng chưa kiểm được', { pending: 4, unreachable: 2 })
    }
    return base(p, i)
  }) as typeof api)
  await render('/room-checks/12', 'DORM_STAFF')
  await see('DOM_A-101')
  await act(async () => ([...document.querySelectorAll('.ant-segmented-item')].find((e) => e.textContent?.startsWith('Chưa kiểm')) as HTMLElement).click())
  await vi.waitFor(() => expect(text()).not.toContain('DOM_A-101'))
  expect(text()).toContain('DOM_A-102')
  await click('Gửi kết quả')
  await see('4 phòng chưa kiểm')
  expect(text()).toContain('2 phòng không vào được')
  expect(text()).toContain('đợt kiểm bù 3 ngày')
  await click('Vẫn gửi')
  await vi.waitFor(() => expect(sent('/admin/check-runs/12/submit')).toEqual([{ confirmed: false }, { confirmed: true }]))
  await see('Đã gửi kết quả')
}, 15000)

test('đợt đã gửi chỉ xem: không nút gửi, ngăn phòng không nút lưu', async () => {
  theRun = { ...run, status: 'SUBMITTED', overdue: false }
  await render('/room-checks/12')
  await openRoom(102)
  for (const b of ['Gửi kết quả', 'Lưu phòng', 'Không vào được']) expect(button(b)).toBeUndefined()
  expect(field('Tình trạng Bàn học B1')).toBeNull()
})

test('kiểm phòng: đồ chung trước, điền sẵn theo sổ, hỏng phải có ghi chú, lưu báo số phiếu', async () => {
  await render('/room-checks/12', 'DORM_STAFF')
  await openRoom(102)
  expect(text()!.indexOf('Đồ dùng chung')).toBeLessThan(text()!.indexOf('Giường B1'))
  expect(text()!.indexOf('Giường B1')).toBeLessThan(text()!.indexOf('Giường B2'))
  expect(text()).toContain('SC-000007')
  expect(picked('Quạt')).toBe('Hỏng')
  expect(picked('Bàn học B1')).toBe('Tốt')
  await mark('Bàn học B1', 'Hỏng')
  expect(button('Lưu phòng')!.disabled).toBe(true)
  await type('Ghi chú Bàn học B1', 'Gãy chân')
  await click('Lưu phòng')
  await vi.waitFor(() => expect(sent('/admin/check-runs/12/rooms/102', 'PUT')).toEqual([{
    items: [
      { assetId: 1, before: 'OK', condition: 'DAMAGED', note: 'Gãy chân' },
      { assetId: 2, before: 'OK', condition: 'OK', note: null },
      { assetId: 3, before: 'DAMAGED', condition: 'DAMAGED', note: null },
    ],
    note: null, photoIds: [], checkedAt: null,
  }]))
  await see('mở 1 phiếu sửa chữa')
}, 15000)

test('sổ đổi giữa chừng: tải lại, giữ món không đổi, báo món đã đổi', async () => {
  let first = true
  vi.mocked(api).mockImplementation((async (p: string, i?: RequestInit) => {
    if (p === '/admin/check-runs/12/rooms/102' && i?.method === 'PUT' && first) {
      first = false
      lines = [{ ...lines[0], before: 'MISSING', condition: 'MISSING' }, lines[1], lines[2]]
      throw new ApiErrorResponse(409, 'ASSETS_CHANGED', 'Sổ tài sản của phòng vừa đổi, hãy tải lại', null)
    }
    return base(p, i)
  }) as typeof api)
  await render('/room-checks/12', 'DORM_STAFF')
  await openRoom(102)
  await mark('Bàn học B1', 'Hỏng')
  await type('Ghi chú Bàn học B1', 'Gãy chân')
  await mark('Bàn học B2', 'Hỏng')
  await type('Ghi chú Bàn học B2', 'Mặt bàn nứt')
  await click('Lưu phòng')
  await see('Sổ vừa đổi, hãy xem lại: Bàn học B1')
  expect(picked('Bàn học B1')).toBe('Mất')
  expect(picked('Bàn học B2')).toBe('Hỏng')
  expect((field('Ghi chú Bàn học B2') as HTMLInputElement).value).toBe('Mặt bàn nứt')
  await click('Lưu phòng')
  await vi.waitFor(() => expect(sent('/admin/check-runs/12/rooms/102', 'PUT')).toHaveLength(2))
  expect(sent('/admin/check-runs/12/rooms/102', 'PUT')[1].items[0]).toEqual({ assetId: 1, before: 'MISSING', condition: 'MISSING', note: null })
}, 15000)

test('ghi chú gõ nhầm rồi chuyển lại Tốt thì không gửi', async () => {
  await render('/room-checks/12', 'DORM_STAFF')
  await openRoom(102)
  await mark('Bàn học B1', 'Hỏng')
  await type('Ghi chú Bàn học B1', 'Gãy chân')
  await mark('Bàn học B1', 'Tốt')
  await click('Lưu phòng')
  await vi.waitFor(() => expect(sent('/admin/check-runs/12/rooms/102', 'PUT')[0].items[0].note).toBeNull())
}, 15000)

test('món chưa đụng tới mà sổ đổi hoặc món mới thêm cũng được nêu tên', async () => {
  let first = true
  vi.mocked(api).mockImplementation((async (p: string, i?: RequestInit) => {
    if (p === '/admin/check-runs/12/rooms/102' && i?.method === 'PUT' && first) {
      first = false
      lines = [lines[0], { ...lines[1], before: 'DAMAGED', condition: 'DAMAGED' }, lines[2], line(4, 'Đèn', null)]
      throw new ApiErrorResponse(409, 'ASSETS_CHANGED', 'Sổ tài sản của phòng vừa đổi, hãy tải lại', null)
    }
    return base(p, i)
  }) as typeof api)
  await render('/room-checks/12', 'DORM_STAFF')
  await openRoom(102)
  await click('Lưu phòng')
  await see('Sổ vừa đổi, hãy xem lại: Bàn học B2, Đèn')
}, 15000)

test('người khác vừa lưu phòng: giữ ảnh của họ, nêu ghi chú của họ trước khi thay', async () => {
  const theirs = '2026-12-02T03:00:00Z'
  let saved = false
  vi.mocked(api).mockImplementation((async (p: string, i?: RequestInit) => {
    if (p === '/admin/check-runs/12/rooms/102') {
      if (i?.method === 'PUT' && !saved) {
        saved = true
        throw new ApiErrorResponse(409, 'ROOM_CHANGED', 'Phòng vừa được người khác lưu', null)
      }
      if (i?.method !== 'PUT' && saved) return { room: { ...room(102, 'DONE'), checkedAt: theirs }, lines, note: 'Tường ẩm', photoIds: ['p1'] }
    }
    return base(p, i)
  }) as typeof api)
  await render('/room-checks/12', 'DORM_STAFF')
  await openRoom(102)
  await type('Ghi chú của phòng', 'Phòng sạch')
  await click('Lưu phòng')
  await see('Người khác vừa ghi: “Tường ẩm”')
  await click('Lưu phòng')
  await vi.waitFor(() => expect(sent('/admin/check-runs/12/rooms/102', 'PUT')).toHaveLength(2))
  expect(sent('/admin/check-runs/12/rooms/102', 'PUT')[1]).toMatchObject({ note: 'Phòng sạch', photoIds: ['p1'], checkedAt: theirs })
}, 15000)

test('đợt bị gửi trong lúc ghi: lựa chọn chưa lưu không hiện như kết quả', async () => {
  vi.mocked(api).mockImplementation((async (p: string, i?: RequestInit) => {
    if (p === '/admin/check-runs/12/rooms/102' && i?.method === 'PUT') {
      theRun = { ...run, status: 'SUBMITTED' }
      throw new ApiErrorResponse(409, 'RUN_SUBMITTED', 'Đợt kiểm đã gửi kết quả', null)
    }
    return base(p, i)
  }) as typeof api)
  await render('/room-checks/12', 'DORM_STAFF')
  await openRoom(102)
  await mark('Bàn học B1', 'Hỏng')
  await type('Ghi chú Bàn học B1', 'Gãy chân')
  await click('Lưu phòng')
  await vi.waitFor(() => expect(button('Lưu phòng')).toBeUndefined())
  expect(text()).not.toContain('Gãy chân')
}, 15000)

test('phòng chưa có món nào trong sổ vẫn ghi chú và lưu được', async () => {
  lines = []
  await render('/room-checks/12', 'DORM_STAFF')
  await see('DOM_A-102')
  await act(async () => (document.querySelector('[data-testid="room-102"]') as HTMLElement).click())
  await see('Sổ tài sản của phòng chưa có món nào')
  await type('Ghi chú của phòng', 'Phòng trống')
  await click('Lưu phòng')
  await vi.waitFor(() => expect(sent('/admin/check-runs/12/rooms/102', 'PUT')[0]).toMatchObject({ items: [], note: 'Phòng trống' }))
}, 15000)

test('đóng ngăn khi chưa lưu thì hỏi lại', async () => {
  await render('/room-checks/12', 'DORM_STAFF')
  await openRoom(102)
  await mark('Bàn học B1', 'Hỏng')
  await act(async () => (document.querySelector('.ant-drawer-close') as HTMLElement).click())
  await see('Bỏ kết quả chưa lưu?')
  expect(field('Tình trạng Bàn học B1')).toBeTruthy()
  await click('Bỏ')
  await vi.waitFor(() => expect(field('Tình trạng Bàn học B1')).toBeNull())
}, 15000)

test('không vào được', async () => {
  await render('/room-checks/12', 'DORM_STAFF')
  await openRoom(102)
  await click('Không vào được')
  await vi.waitFor(() => expect(sent('/admin/check-runs/12/rooms/102/unreachable')).toHaveLength(1))
})
