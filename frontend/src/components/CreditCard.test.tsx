// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api } from '../api/client'
import type { Credit } from '../api/types'
import { useAuth } from '../auth/AuthContext'
import { CreditCard } from './CreditCard'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn() }))
vi.mock('../auth/AuthContext', () => ({ useAuth: vi.fn() }))

const CREDIT: Credit = {
  score: 45, start: 100, minToRegister: 50,
  violations: [
    { id: 9, occurredOn: '2026-10-20', content: 'Về ký túc xá sau giờ đóng cửa', points: 25, recordedBy: 'Trần Văn Quản',
      recordedAt: '2026-10-20T16:30:00Z', cancelled: false, cancelledBy: null, cancelledAt: null, cancelReason: null },
    { id: 8, occurredOn: '2026-09-25', content: 'Nấu ăn bằng bếp điện trong phòng', points: 30, recordedBy: 'Trần Văn Quản',
      recordedAt: '2026-09-25T13:00:00Z', cancelled: true, cancelledBy: 'Trần Văn Quản', cancelledAt: '2026-09-26T02:00:00Z',
      cancelReason: 'Ghi nhầm sinh viên cùng phòng' },
  ],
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
  vi.mocked(api).mockReset()
})

async function render(roles: string[], path: string, studentId?: number) {
  vi.mocked(useAuth).mockReturnValue({ user: { roles } } as unknown as ReturnType<typeof useAuth>)
  vi.mocked(api).mockImplementation(async () => CREDIT)
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient()}><App><CreditCard path={path} studentId={studentId} /></App></QueryClientProvider>))
  await vi.waitFor(() => expect(document.body.textContent).toContain('45 / 100'))
}

const button = (text: string) =>
  Array.from(document.querySelectorAll<HTMLButtonElement>('button')).find((b) => b.textContent?.replace(/\s/g, '') === text.replace(/\s/g, ''))

test('hiện điểm, vi phạm đã hủy có nhãn Đã hủy', async () => {
  await render(['DORM_STAFF'], '/admin/students/5/credit', 5)
  expect(document.body.textContent).toContain('dưới mức tối thiểu 50 để đăng ký')
  expect(document.body.textContent).toContain('Đã hủy')
  expect(document.body.textContent).toContain('Đang tính')
  expect(document.body.textContent).toContain('Về ký túc xá sau giờ đóng cửa')
})

test('quản lý thấy Ghi vi phạm và Hủy', async () => {
  await render(['DORM_MANAGER'], '/admin/students/5/credit', 5)
  expect(button('Ghi vi phạm')).toBeDefined()
  expect(button('Hủy')).toBeDefined()
})

test('nhân viên quầy chỉ xem', async () => {
  await render(['DORM_STAFF', 'ACCOUNTANT'], '/admin/students/5/credit', 5)
  expect(button('Ghi vi phạm')).toBeUndefined()
  expect(button('Hủy')).toBeUndefined()
})

test('trang sinh viên không có nút', async () => {
  await render(['DORM_MANAGER'], '/me/credit')
  expect(button('Ghi vi phạm')).toBeUndefined()
  expect(button('Hủy')).toBeUndefined()
})

test('hủy gửi lý do', async () => {
  await render(['DORM_MANAGER'], '/admin/students/5/credit', 5)
  await act(async () => button('Hủy')!.click())
  const reason = await vi.waitFor(() => {
    const el = document.querySelector<HTMLTextAreaElement>('.ant-modal textarea')
    expect(el).not.toBeNull()
    return el!
  })
  await act(async () => {
    const set = Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype, 'value')!.set!
    set.call(reason, 'Ghi nhầm sinh viên cùng phòng')
    reason.dispatchEvent(new Event('input', { bubbles: true }))
  })
  await act(async () => button('Hủy vi phạm')!.click())
  await vi.waitFor(() => expect(api).toHaveBeenCalledWith('/admin/students/5/violations/9/cancel',
    expect.objectContaining({ method: 'POST', body: JSON.stringify({ reason: 'Ghi nhầm sinh viên cùng phòng' }) })))
})

test('dòng đã hủy ghi rõ ai hủy, lúc nào, vì sao', async () => {
  await render(['DORM_STAFF'], '/admin/students/5/credit', 5)
  expect(document.body.textContent).toContain('Trần Văn Quản hủy lúc')
  expect(document.body.textContent).toContain('Ghi nhầm sinh viên cùng phòng')
})

test('mở hủy vi phạm khác thì ô lý do trống', async () => {
  vi.mocked(useAuth).mockReturnValue({ user: { roles: ['DORM_MANAGER'] } } as unknown as ReturnType<typeof useAuth>)
  const two: Credit = { ...CREDIT, violations: [CREDIT.violations[0], { ...CREDIT.violations[0], id: 10, content: 'Hút thuốc trong phòng' }] }
  vi.mocked(api).mockImplementation(async () => two)
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient()}><App><CreditCard path="/admin/students/5/credit" studentId={5} /></App></QueryClientProvider>))
  await vi.waitFor(() => expect(document.body.textContent).toContain('Hút thuốc trong phòng'))
  const cancels = () => Array.from(document.querySelectorAll<HTMLButtonElement>('.ant-table button'))
  await act(async () => cancels()[0].click())
  const box = () => document.querySelector<HTMLTextAreaElement>('.ant-modal-wrap:not([style*="display: none"]) textarea')!
  await vi.waitFor(() => expect(box()).not.toBeNull())
  await act(async () => {
    Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype, 'value')!.set!.call(box(), 'Ghi nhầm sinh viên cùng phòng')
    box().dispatchEvent(new Event('input', { bubbles: true }))
  })
  await act(async () => button('Đóng')!.click())
  await act(async () => cancels()[1].click())
  await vi.waitFor(() => expect(document.body.textContent).toContain('Hút thuốc trong phòng (trừ'))
  expect(box().value).toBe('')
})

test('lịch chọn ngày vi phạm không tự khóa ngày theo giờ máy (máy chủ kiểm tra theo giờ nghiệp vụ)', async () => {
  await render(['DORM_MANAGER'], '/admin/students/5/credit', 5)
  await act(async () => button('Ghi vi phạm')!.click())
  const input = await vi.waitFor(() => {
    const el = document.querySelector<HTMLInputElement>('.ant-modal .ant-picker input')
    expect(el).not.toBeNull()
    return el!
  })
  await act(async () => {
    input.dispatchEvent(new MouseEvent('mousedown', { bubbles: true }))
    input.focus()
    input.click()
  })
  await vi.waitFor(() => expect(document.querySelectorAll('.ant-picker-cell').length).toBeGreaterThan(0))
  expect(document.querySelectorAll('.ant-picker-cell-in-view.ant-picker-cell-disabled').length).toBe(0)
})

// Lát 29: the card speaks to whoever reads it. A student reads "bạn" and a list; staff keep their words and table.
async function renderScore(score: number, studentId?: number) {
  vi.mocked(useAuth).mockReturnValue({ user: { roles: studentId ? ['DORM_STAFF'] : ['STUDENT'] } } as unknown as ReturnType<typeof useAuth>)
  vi.mocked(api).mockImplementation(async () => ({ ...CREDIT, score }))
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient()}><App>
      <CreditCard path={studentId ? `/admin/students/${studentId}/credit` : '/me/credit'} studentId={studentId} />
    </App></QueryClientProvider>))
  await vi.waitFor(() => expect(document.body.textContent).toContain(`${score} / 100`))
}

test('sinh viên đủ điểm: câu nói với bạn, vi phạm là danh sách', async () => {
  await renderScore(90)
  expect(document.body.textContent).toContain('Bạn đủ điểm đăng ký ở KTX (tối thiểu 50)')
  expect(document.querySelector('table')).toBeNull()
  const items = Array.from(document.querySelectorAll('.ant-list-item')).map((i) => i.textContent)
  expect(items).toHaveLength(2)
  expect(items[0]).toContain('Về ký túc xá sau giờ đóng cửa')
  expect(items[0]).toContain('20/10/2026')
  expect(items[0]).toContain('−25 điểm')
  expect(items[0]).toContain('Đang tính')
  expect(items[1]).toContain('Đã hủy')
  expect(items[1]).toContain('Ghi nhầm sinh viên cùng phòng')
})

test('sinh viên dưới mức: nói rõ chưa đăng ký được', async () => {
  await renderScore(45)
  expect(document.body.textContent).toContain('Điểm của bạn dưới mức tối thiểu 50 nên chưa đăng ký được KTX')
})

test('nhân viên xem: câu chữ và bảng giữ nguyên', async () => {
  await renderScore(90, 7)
  expect(document.body.textContent).toContain('Đủ điểm đăng ký (tối thiểu 50)')
  expect(document.body.textContent).not.toContain('Bạn đủ điểm')
  expect(Array.from(document.querySelectorAll('th')).map((t) => t.textContent)).toContain('Người ghi')
})
