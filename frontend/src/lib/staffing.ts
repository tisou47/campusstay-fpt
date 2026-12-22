import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { api } from '../api/client'
import type { BuildingRef, Shift } from '../api/types'
import { useCatalogs } from '../pages/RoomFormModal'

export const WEEKDAYS = ['Thứ Hai', 'Thứ Ba', 'Thứ Tư', 'Thứ Năm', 'Thứ Sáu', 'Thứ Bảy', 'Chủ nhật']

/** "08:00–16:00"; a shift ending at or before its start runs past midnight. */
export const shiftText = (s: Shift) => `${s.startsAt}–${s.endsAt}${s.endsAt <= s.startsAt ? ' (hôm sau)' : ''}`

export const shiftsOn = (shifts: Shift[], weekday: number) =>
  shifts.filter((s) => s.weekday === weekday).sort((a, b) => a.startsAt.localeCompare(b.startsAt))

const day = (iso: string, plus: number) => {
  const d = new Date(`${iso}T00:00:00Z`)
  d.setUTCDate(d.getUTCDate() + plus)
  return d
}
const dm = (d: Date) => `${String(d.getUTCDate()).padStart(2, '0')}/${String(d.getUTCMonth() + 1).padStart(2, '0')}`

/** The Monday {@code n} weeks from {@code monday}. */
export const weeksFrom = (monday: string, n: number) => day(monday, 7 * n).toISOString().slice(0, 10)

/** "07/12 – 13/12/2026". */
export const weekLabel = (monday: string) => {
  const end = day(monday, 6)
  return `${dm(day(monday, 0))} – ${dm(end)}/${end.getUTCFullYear()}`
}

const MINE = 'mine'

/**
 * The Tòa filter of Sửa chữa and Việc cần làm (plan Việc 3): "Tòa của tôi" comes first and is chosen until the person
 * picks another, only when they have buildings; when /staffing/me fails, every building as before.
 */
export function useBuildingFilter(preferMine: boolean) {
  const { buildings } = useCatalogs()
  const me = useQuery({
    queryKey: ['staffing', 'me'],
    queryFn: () => api<{ buildings: BuildingRef[] }>('/admin/staffing/me'),
    retry: false,
  })
  const mine = me.data?.buildings ?? []
  // undefined: not chosen yet; null: cleared.
  const [picked, setPicked] = useState<number | typeof MINE | null>()
  const value = picked === undefined ? (preferMine && mine.length > 0 ? MINE : undefined) : picked ?? undefined
  return {
    /** Wait for it, so the list does not load twice. */
    ready: !me.isPending,
    value,
    onChange: (v: number | typeof MINE | undefined) => setPicked(v ?? null),
    options: [
      ...(mine.length > 0 ? [{ value: MINE as number | typeof MINE, label: 'Tòa của tôi' }] : []),
      ...buildings.map((b) => ({ value: b.id as number | typeof MINE, label: b.code })),
    ],
    apply: (params: URLSearchParams) => {
      if (value === MINE) params.set('myBuildings', 'true')
      else if (value !== undefined) params.set('buildingId', String(value))
    },
  }
}
