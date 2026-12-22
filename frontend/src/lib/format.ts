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

/** Demo clock offset: 90000 → "+1 ngày 1 giờ"; -86400 → "-1 ngày" (demo seed pinned before real time); 0 → "không lệch". */
export function formatOffset(seconds: number): string {
  if (seconds === 0) return 'không lệch'
  const abs = Math.abs(seconds)
  const days = Math.floor(abs / 86400)
  const hours = Math.floor((abs % 86400) / 3600)
  const parts = [days ? `${days} ngày` : '', hours ? `${hours} giờ` : ''].filter(Boolean)
  return (seconds > 0 ? '+' : '-') + (parts.join(' ') || `${Math.floor(abs / 60)} phút`)
}
/** "2026-12-09T07:30:00Z" in Asia/Ho_Chi_Minh → "09/12/2026 14:30", whatever the browser's time zone. */
export function formatZoned(iso: string, zone: string): string {
  if (Number.isNaN(Date.parse(iso))) return iso
  const parts = new Intl.DateTimeFormat('en-GB', {
    timeZone: zone, day: '2-digit', month: '2-digit', year: 'numeric', hour: '2-digit', minute: '2-digit', hourCycle: 'h23',
  }).formatToParts(new Date(iso))
  const p = Object.fromEntries(parts.map((x) => [x.type, x.value]))
  return `${p.day}/${p.month}/${p.year} ${p.hour}:${p.minute}`
}

/** The business (demo clock) day as YYYY-MM-DD in its zone: default dates must follow it, not the browser's clock. */
export function businessDay(clock: { now: string; zone: string }): string {
  return new Intl.DateTimeFormat('en-CA', { timeZone: clock.zone, year: 'numeric', month: '2-digit', day: '2-digit' })
    .format(new Date(clock.now))
}

const DAY = 86_400_000

/** Round-2 price, as the backend's MoneyPolicy.priceFrom: price × days from move-in to term end ÷ term days, down to the thousand. */
export function priceFrom(price: number, startDate: string, endDate: string, moveInOn: string | null): number {
  if (!moveInOn || moveInOn === startDate) return price
  const total = (Date.parse(endDate) - Date.parse(startDate)) / DAY
  if (total <= 0) return 0
  const remaining = Math.min(Math.max((Date.parse(endDate) - Date.parse(moveInOn)) / DAY, 0), total)
  // One division of exact integers, so 4.500.000 does not come out as 4.499.999,99.
  return Math.floor((price * remaining) / (total * 1000)) * 1000
}
