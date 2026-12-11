import { describe, expect, it } from 'vitest'
import { changedSince, defaultDamage, groupItems } from './inspection'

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

describe('groupItems', () => {
  it('groups by category in order of first appearance, keeping item order', () => {
    const items = [
      { code: 'BED', category: 'Nội thất' },
      { code: 'AIR_CON', category: 'Thiết bị' },
      { code: 'DESK', category: 'Nội thất' },
      { code: 'CURTAIN', category: 'Thiết bị' },
    ]
    expect(groupItems(items).map((g) => [g.category, g.items.map((i) => i.code)])).toEqual([
      ['Nội thất', ['BED', 'DESK']],
      ['Thiết bị', ['AIR_CON', 'CURTAIN']],
    ])
  })
})
