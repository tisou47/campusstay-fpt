const pct = new Intl.NumberFormat('vi-VN', { minimumFractionDigits: 1, maximumFractionDigits: 1 })

/** 66.7 → "66,7%" (spec §4: one decimal). */
export function percent(n: number): string {
  return pct.format(n) + '%'
}

/** "2026-10" → "T10/2026" */
export function monthLabel(ym: string): string {
  const [y, m] = ym.split('-')
  return `T${Number(m)}/${y}`
}

/** Bar heights in % of the largest month; a month with net refunds shows as 0. */
export function barPercents(amounts: number[]): number[] {
  const max = Math.max(0, ...amounts)
  return amounts.map((a) => (max === 0 ? 0 : Math.round((Math.max(0, a) / max) * 100)))
}
