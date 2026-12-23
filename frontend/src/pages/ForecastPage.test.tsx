// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api, ApiErrorResponse } from '../api/client'
import type { Forecast, PastTermView } from '../api/types'
import { ForecastPage } from './ForecastPage'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))
const roles = vi.hoisted(() => ({ mine: ['DORM_MANAGER'] }))
vi.mock('../auth/useHasRole', () => ({ useHasRole: (...r: string[]) => r.some((x) => roles.mine.includes(x)) }))

const FORECAST: Forecast = {
  term: { id: 2, name: 'Spring2027', startDate: '2027-01-04' }, termsUsed: 3, confidence: 'MEDIUM',
  residents: 65, beds: 200, rate: 32.5, rateLow: 28.1, rateHigh: 36.9, renewalRate: 70.8, renewals: 21, fresh: 44, latePercent: 7.7,
  roomFee: 130000000, missingPrices: [], renewalPhase: 'OPEN', newPhase: 'BEFORE',
  renewalRule: { kind: 'SAME_SEASON', terms: ['Spring2026'] }, freshRule: { kind: 'SAME_SEASON', terms: ['Spring2026'] },
  rooms: [
    { roomTypeId: 1, roomTypeName: 'Phòng 4 người', gender: 'MALE', beds: 24, residents: 24, shortBy: 3, paid: 10, price: 2500000 },
    { roomTypeId: 1, roomTypeName: 'Phòng 4 người', gender: 'FEMALE', beds: 24, residents: 20, shortBy: 0, paid: 8, price: 2500000 },
  ],
  history: [
    { name: 'Spring2026', manual: true, source: 'Giả lập', bedsKnown: true, beds: 200, residents: 26, renewals: 17, rate: 13, renewalRate: 70.8, latePercent: 7.7 },
    { name: 'Summer2026', manual: false, source: null, bedsKnown: false, beds: 200, residents: 16, renewals: 12, rate: 8, renewalRate: 46.2, latePercent: null },
    { name: 'Fall2026', manual: false, source: null, bedsKnown: true, beds: 200, residents: 30, renewals: null, rate: 15, renewalRate: null, latePercent: null },
  ],
  checks: [{ term: 'Fall2026', predicted: 12, actual: 15, diff: -3 }], averageError: 3,
}
const PAST: PastTermView[] = [{
  id: 9, season: 'SPRING', year: 2026, name: 'Spring2026', latePercent: 7.7, source: 'Giả lập',
  rooms: [{ roomTypeId: 1, roomTypeName: 'Phòng 4 người', gender: 'MALE', beds: 24, residents: 5, renewals: null }],
}]

let root: Root
let forecast: Forecast
let comment: () => Promise<unknown>
let save: () => Promise<unknown>
beforeEach(() => {
  roles.mine = ['DORM_MANAGER']
  forecast = FORECAST
  comment = async () => ({ comment: null })
  save = async () => PAST[0]
  const media = { matches: false, addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {} }
  vi.stubGlobal('matchMedia', () => media)
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  vi.mocked(api).mockReset().mockImplementation(async (path: string, init?: RequestInit) => {
    if (path === '/forecast') return forecast
    if (path === '/forecast/comment') return comment()
    if (path.startsWith('/admin/past-terms')) return init?.method ? save() : PAST
    if (path.startsWith('/admin/room-types')) return [{ id: 1, code: 'R4', name: 'Phòng 4 người', active: true }]
    return []
  })
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  document.body.innerHTML = ''
  vi.unstubAllGlobals()
})

const text = () => document.body.textContent ?? ''
const button = (label: string) => Array.from(document.querySelectorAll('button')).find((b) => b.textContent === label || b.getAttribute('aria-label') === label)
const click = (label: string) => act(async () => button(label)!.click())
async function open() {
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter><App><ForecastPage /></App></MemoryRouter>
    </QueryClientProvider>))
  await vi.waitFor(() => {
    expect(vi.mocked(api)).toHaveBeenCalledWith('/forecast')
    expect(document.querySelector('.ant-skeleton')).toBeNull()
  })
}

test('có đủ số, khoảng, cách tính và chỗ thiếu', async () => {
  await open()
  for (const s of ['Dự báo kỳ tới: Spring2027', 'Dựa trên 3 kỳ', 'Tin cậy: Trung bình', '32,5%', '28,1% đến 36,9%', '130.000.000',
    '30 người ở Fall2026 × 70,8% gia hạn (theo Spring2026) ≈ 21 người', 'Người mới thường khoảng 9 (theo Spring2026)',
    'tính 44 người', 'Thiếu 3 chỗ', 'Ước lượng thô', 'Giả lập', 'theo số giường hiện tại', 'không rõ']) expect(text()).toContain(s)
})

test('chưa có kỳ tới: bảo tạo kỳ, vẫn thấy lịch sử, không có số dự báo giả', async () => {
  forecast = { ...FORECAST, term: null, confidence: null, residents: null, beds: null, rate: null, rateLow: null, rateHigh: null, renewalRate: null,
    renewals: null, fresh: null, latePercent: null, roomFee: null, renewalRule: null, freshRule: null, renewalPhase: null, newPhase: null, rooms: [] }
  await open()
  expect(text()).toContain('Chưa có kỳ nào sắp tới')
  expect(text()).toContain('Fall2026')
  expect(button('Nhận xét bằng AI')).toBeUndefined()
})

test('không có lịch sử thì nói rõ, không hiện 0%', async () => {
  forecast = { ...FORECAST, termsUsed: 0, confidence: null, residents: null, rate: null, rateLow: null, rateHigh: null, renewalRate: null, renewals: null,
    fresh: null, latePercent: null, roomFee: null, renewalRule: null, freshRule: null, rooms: [], history: [], checks: [], averageError: null }
  await open()
  expect(text()).toContain('Chưa có số liệu kỳ cũ nào')
  expect(text()).not.toMatch(/(?<![\d,])0(,0)?%/)
})

test('tin cậy thấp, thiếu giá, chưa đủ kỳ để tính khoảng', async () => {
  forecast = { ...FORECAST, confidence: 'LOW', termsUsed: 1, rateLow: null, rateHigh: null, missingPrices: ['Phòng 6 người'],
    renewalRate: null, renewals: null, fresh: null, renewalRule: { kind: 'TOTAL_ONLY', terms: ['Fall2026'] }, freshRule: { kind: 'TOTAL_ONLY', terms: ['Fall2026'] } }
  await open()
  for (const s of ['Tin cậy: Thấp', 'Chưa đủ kỳ để tính khoảng', 'Chưa có giá: Phòng 6 người', 'Chưa tách được người gia hạn và người mới']) expect(text()).toContain(s)
})

test('AI: có nhận xét thì hiện kèm nhãn; không có hoặc lỗi thì báo nhẹ', async () => {
  await open()
  await click('Nhận xét bằng AI')
  await vi.waitFor(() => expect(text()).toContain('Chưa có nhận xét của AI'))
  comment = async () => { throw new ApiErrorResponse(500, 'INTERNAL_ERROR', 'Đã có lỗi xảy ra', null) }
  await click('Thử lại')
  await vi.waitFor(() => expect(text()).toContain('Chưa có nhận xét của AI'))
  comment = async () => ({ comment: { tomTat: 'Kỳ tới đông hơn.', dangChuY: ['Phòng 4 người thiếu chỗ'], nenChuanBi: [] } })
  await click('Thử lại')
  await vi.waitFor(() => expect(text()).toContain('AI viết'))
  for (const s of ['Kỳ tới đông hơn.', 'Phòng 4 người thiếu chỗ', 'AI viết', 'chỉ để tham khảo']) expect(text()).toContain(s)
  expect(text()).not.toContain('Nên chuẩn bị')
})

test('không phải quản lý thì không có nút sửa', async () => {
  roles.mine = ['DORM_STAFF']
  await open()
  expect(button('Nhận xét bằng AI')).toBeDefined()
  for (const b of ['Thêm kỳ cũ', 'Sửa Spring2026', 'Xóa Spring2026']) expect(button(b)).toBeUndefined()
})

test('sửa kỳ cũ gửi đúng số, ô gia hạn trống là không rõ; lỗi hiện đúng câu và giữ hộp', async () => {
  save = async () => { throw new ApiErrorResponse(422, 'PAST_TERM_NUMBERS', 'Phòng 4 người Nam: gia hạn nhiều hơn số người ở', null) }
  await open()
  await vi.waitFor(() => expect(button('Sửa Spring2026')).toBeDefined())
  await click('Sửa Spring2026')
  await vi.waitFor(() => expect(document.querySelector<HTMLInputElement>('[aria-label="Số giường, Phòng 4 người Nam"]')?.value).toBe('24'))
  await vi.waitFor(() => expect(button('Lưu')!.disabled).toBe(false))
  await click('Lưu')
  await vi.waitFor(() => expect(text()).toContain('gia hạn nhiều hơn số người ở'))
  const call = vi.mocked(api).mock.calls.find(([p, i]) => p === '/admin/past-terms/9' && i?.method === 'PUT')!
  expect(JSON.parse(String(call[1]!.body))).toEqual({
    season: 'SPRING', year: 2026, latePercent: 7.7, source: 'Giả lập',
    rooms: [{ roomTypeId: 1, gender: 'MALE', beds: 24, residents: 5, renewals: null }],
  })
  expect(document.querySelector('.ant-modal')).not.toBeNull()
})

test('tải lỗi thì báo lỗi, không nói là chưa có số liệu', async () => {
  vi.mocked(api).mockImplementation(async () => { throw new ApiErrorResponse(500, 'INTERNAL_ERROR', 'Đã có lỗi xảy ra', null) })
  await open()
  await vi.waitFor(() => expect(text()).toContain('Không tải được số liệu kỳ cũ'))
  expect(text()).not.toContain('Chưa có số liệu kỳ cũ nào')
})
