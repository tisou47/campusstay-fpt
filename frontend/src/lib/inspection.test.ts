import { describe, expect, it } from 'vitest'
import { changedSince, defaultDamage } from './inspection'

const item = (code: string, condition: 'OK' | 'DAMAGED' | 'MISSING', damagePrice = 100) => ({ code, name: code, condition, note: null, damagePrice })

describe('changedSince', () => {
  it('flags only items that were OK at check-in and are now damaged or missing', () => {
    const before = [item('CURTAIN', 'DAMAGED'), item('WARDROBE_KEY', 'OK'), item('BED', 'OK')]
    const now = { CURTAIN: 'DAMAGED', WARDROBE_KEY: 'MISSING', BED: 'OK', CEILING_LIGHT: 'DAMAGED' } as const
    expect([...changedSince(before, now)]).toEqual(['WARDROBE_KEY'])
  })

  it('flags nothing without a check-in record', () => {
    expect(changedSince([], { CURTAIN: 'MISSING' }).size).toBe(0)
  })
})

describe('defaultDamage', () => {
  it('sums the current prices of the changed items', () => {
    const items = [{ code: 'WARDROBE_KEY', damagePrice: 100000 }, { code: 'CURTAIN', damagePrice: 500000 }]
    expect(defaultDamage(items, new Set(['WARDROBE_KEY']))).toBe(100000)
  })
})
