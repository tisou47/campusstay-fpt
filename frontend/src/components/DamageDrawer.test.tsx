// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App } from 'antd'
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api, blobUrl } from '../api/client'
import { DamageDrawer } from './DamageDrawer'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
vi.mock('../api/client', async (original) => ({ ...(await original<object>()), api: vi.fn(), blobUrl: vi.fn() }))
vi.mock('../auth/useHasRole', () => ({ useHasRole: () => true }))

const detail = (photoIds: string[]) => ({
  review: {
    booking: { id: 1, status: 'CHECKOUT_REVIEW' }, checkIn: null, checkOut: null,
    review: {
      items: [{ code: 'CEILING_LIGHT', name: 'Đèn trần', condition: 'MISSING', note: null, damagePrice: 300000 }],
      photoIds, damageAmount: null, damageReason: null, statement: { changedItems: [] },
    },
  },
  charges: [],
  disputes: [],
  photos: { staff: { sha256: 'abcdef0123456789', capturedAt: null } },
})

let root: Root
beforeEach(() => {
  const media = { matches: false, addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {} }
  vi.stubGlobal('matchMedia', () => media)
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
  vi.mocked(blobUrl).mockImplementation(async (path: string) => `blob:${path}`)
  URL.revokeObjectURL = () => {}
  root = createRoot(document.body.appendChild(document.createElement('div')))
})
afterEach(() => {
  act(() => root.unmount())
  vi.unstubAllGlobals()
})

async function open(photoIds: string[]) {
  vi.mocked(api).mockResolvedValue(detail(photoIds))
  await act(async () => root.render(
    <QueryClientProvider client={new QueryClient()}><App><DamageDrawer bookingId={1} onClose={() => {}} /></App></QueryClientProvider>))
  await vi.waitFor(() => expect(document.body.textContent).toContain('Ảnh toàn cảnh trả phòng'))
}

test('the manager sees the photos the clerk took at the review, with their hash', async () => {
  await open(['staff'])
  expect(document.body.textContent).toContain('Ảnh nhân viên chụp lúc kiểm tra')
  await vi.waitFor(() => expect(document.querySelector('img[src="blob:/files/staff"]')).not.toBeNull())
  expect(document.body.textContent).toContain('abcdef01')
})

test('no clerk photo, no empty heading', async () => {
  await open([])
  expect(document.body.textContent).not.toContain('Ảnh nhân viên chụp lúc kiểm tra')
})
