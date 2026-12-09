export type Season = 'SPRING' | 'SUMMER' | 'FALL'

export const SEASONS: { value: Season; label: string }[] = [
  { value: 'SPRING', label: 'Spring' },
  { value: 'SUMMER', label: 'Summer' },
  { value: 'FALL', label: 'Fall' },
]

const vnd = new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND' })

/** 1000000 → "1.000.000 ₫" */
export function formatVnd(amount: number | string): string {
  return vnd.format(Number(amount))
}

/** Default display name of a term, e.g. Fall2026 (same rule as the backend). */
export function termName(season: Season, year: number): string {
  return season.charAt(0) + season.slice(1).toLowerCase() + year
}

/** Thousands separators for money inputs: 1000000 → "1.000.000". */
export const moneyInput = {
  formatter: (v: number | string | undefined) => (v === undefined || v === '' ? '' : String(v).replace(/\B(?=(\d{3})+(?!\d))/g, '.')),
  parser: (v: string | undefined) => (v ? v.replace(/\D/g, '') : '') as unknown as number,
}
