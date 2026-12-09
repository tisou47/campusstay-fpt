import type { Condition, RecordItem } from '../api/types'

/** Codes that were OK on the check-in record and are DAMAGED or MISSING now (same rule as the backend). */
export function changedSince(baseline: RecordItem[], now: Partial<Record<string, Condition>>): Set<string> {
  const okBefore = new Set(baseline.filter((i) => i.condition === 'OK').map((i) => i.code))
  return new Set(Object.entries(now).filter(([code, c]) => c && c !== 'OK' && okBefore.has(code)).map(([code]) => code))
}

/** What the system charges by default: the catalog price of each changed item. */
export function defaultDamage(items: { code: string; damagePrice: number }[], changed: Set<string>): number {
  return items.filter((i) => changed.has(i.code)).reduce((sum, i) => sum + Number(i.damagePrice), 0)
}
