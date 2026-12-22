import { useQueryClient } from '@tanstack/react-query'
import { App } from 'antd'
import { ApiErrorResponse } from '../api/client'

/** Shows an API error, including what `details` carries (missing prices, duplicate rooms, bad settings...). */
export function useApiError() {
  const { notification } = App.useApp()
  const qc = useQueryClient()
  return (err: unknown) => {
    if (!(err instanceof ApiErrorResponse)) {
      notification.error({ title: 'Không kết nối được máy chủ' })
      return
    }
    // The room's things changed while a record was being filled in: show the new lines, keep what was ticked.
    if (err.code === 'MISSING_ITEMS' || err.code === 'UNKNOWN_ITEM') qc.invalidateQueries({ queryKey: ['inspection-items'] })
    notification.error({ title: err.message, description: describe(err.details) })
  }
}

function describe(details: Record<string, unknown> | null) {
  if (!details) return undefined
  if (Array.isArray(details.roomTypes)) {
    return (
      <ul style={{ margin: 0, paddingLeft: 18 }}>
        {(details.roomTypes as { code: string; name: string }[]).map((t) => (
          <li key={t.code}>
            {t.code} — {t.name}
          </li>
        ))}
      </ul>
    )
  }
  if (Array.isArray(details.roomNumbers)) return 'Số phòng bị trùng: ' + details.roomNumbers.join(', ')
  return (
    <ul style={{ margin: 0, paddingLeft: 18 }}>
      {Object.entries(details).map(([k, v]) => (
        <li key={k}>
          {k}: {String(v)}
        </li>
      ))}
    </ul>
  )
}
