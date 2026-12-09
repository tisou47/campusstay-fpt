import type { ReadingRow } from '../api/types'

/** What the clerk has typed for one room; empty prev means "the one filled in from last month". */
export interface ReadingDraft {
  elecPrev: number | null
  elecCurr: number | null
  waterPrev: number | null
  waterCurr: number | null
  meterReplaced: boolean
  note: string
}

export interface ReadingProblem {
  level: 'error' | 'warning'
  message: string
}

/** The same rules as the backend (spec slice 8 §3.2), checked while typing. Errors first, then the anomaly warning. */
export function readingProblem(row: ReadingRow, d: ReadingDraft): ReadingProblem | null {
  if (d.elecCurr == null || d.waterCurr == null) return null
  if (d.meterReplaced && !d.note.trim()) return { level: 'error', message: 'Thay công tơ thì phải ghi lý do' }
  const meters = [
    { what: 'điện', unit: 'kWh', given: d.elecPrev, auto: row.autoElecPrev, curr: d.elecCurr, avg: row.avgElec },
    { what: 'nước', unit: 'm³', given: d.waterPrev, auto: row.autoWaterPrev, curr: d.waterCurr, avg: row.avgWater },
  ]
  for (const m of meters) {
    const prev = m.given ?? m.auto
    if (prev == null) return { level: 'error', message: `Chưa có chỉ số tháng trước: nhập chỉ số đầu ${m.what}` }
    if (m.auto != null && m.given != null && m.given !== m.auto && !d.meterReplaced)
      return { level: 'error', message: `Chỉ số đầu ${m.what} lấy từ tháng trước (${m.auto}); đánh dấu thay công tơ để sửa` }
    if (m.curr < prev) return { level: 'error', message: `Chỉ số cuối ${m.what} nhỏ hơn chỉ số đầu` }
  }
  for (const m of meters) {
    const used = m.curr - (m.given ?? m.auto ?? 0)
    if (m.avg != null && m.avg > 0 && used > 5 * m.avg)
      return { level: 'warning', message: `Mức dùng ${m.what} bất thường: ${used} ${m.unit}, hơn 5 lần trung bình 3 tháng trước` }
  }
  return null
}

/** "2026-10-01" → "10/2026" */
export const monthLabel = (month: string) => `${month.slice(5, 7)}/${month.slice(0, 4)}`

/** prev stays empty (= last month's reading) unless the room has none or its meter was replaced. */
export function draftOf(r: ReadingRow): ReadingDraft {
  return {
    elecPrev: r.meterReplaced || r.autoElecPrev == null ? r.elecPrev : null,
    elecCurr: r.elecCurr,
    waterPrev: r.meterReplaced || r.autoWaterPrev == null ? r.waterPrev : null,
    waterCurr: r.waterCurr,
    meterReplaced: r.meterReplaced,
    note: r.note ?? '',
  }
}

/** After a reload, rooms not typed into yet take the server's values; the rest keep what was typed. */
export function mergeDrafts(drafts: Record<number, ReadingDraft>, rows: ReadingRow[]): Record<number, ReadingDraft> {
  return Object.fromEntries(rows.map((r) => [r.roomId, drafts[r.roomId] ?? draftOf(r)]))
}
