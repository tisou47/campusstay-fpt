import { describe, expect, it } from 'vitest'
import { changedSince, defaultDamage } from './inspection'

const item = (code: string, condition: 'OK' | 'DAMAGED' | 'MISSING', damagePrice = 100) => ({ code, name: code, condition, note: null, damagePrice })

describe('changedSince', () => {
  it('flags only items that were OK at check-in and are now damaged or missing', () => {
    const before = [item('FAN', 'DAMAGED'), item('KEY', 'OK'), item('BED', 'OK')]
    const now = { FAN: 'DAMAGED', KEY: 'MISSING', BED: 'OK', LAMP: 'DAMAGED' } as const
    expect([...changedSince(before, now)]).toEqual(['KEY'])
  })

  it('flags nothing without a check-in record', () => {
    expect(changedSince([], { FAN: 'MISSING' }).size).toBe(0)
  })
})

describe('defaultDamage', () => {
  it('sums the current prices of the changed items', () => {
    const items = [{ code: 'KEY', damagePrice: 100000 }, { code: 'FAN', damagePrice: 400000 }]
    expect(defaultDamage(items, new Set(['KEY']))).toBe(100000)
  })
})
