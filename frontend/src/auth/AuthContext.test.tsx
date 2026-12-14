// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act } from 'react'
import { createRoot } from 'react-dom/client'
import { expect, test } from 'vitest'
import { AuthProvider, useAuth } from './AuthContext'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true

function Logout() {
  return <button onClick={useAuth().logout}>Đăng xuất</button>
}

// Every student shares the keys ['me', …]: the next one on this tab must not see, or save, the last one's answers.
test('đăng xuất xóa dữ liệu đã tải của người trước', async () => {
  const client = new QueryClient()
  client.setQueryData(['me', 'survey'], { answers: { q1: 5 } })
  const root = createRoot(document.body.appendChild(document.createElement('div')))
  await act(async () => root.render(<QueryClientProvider client={client}><AuthProvider><Logout /></AuthProvider></QueryClientProvider>))
  await act(async () => document.querySelector('button')!.click())
  expect(client.getQueryData(['me', 'survey'])).toBeUndefined()
  act(() => root.unmount())
})
