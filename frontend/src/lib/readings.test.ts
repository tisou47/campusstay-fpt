import { describe, expect, it } from 'vitest'
import { draftOf, mergeDrafts, readingProblem, type ReadingDraft } from './readings'
import type { ReadingRow } from '../api/types'

const row = (over: Partial<ReadingRow> = {}): ReadingRow => ({
  roomId: 1, buildingCode: 'DOM_A', roomNumber: '101', required: true, nights: 30,
  autoElecPrev: 1000, autoWaterPrev: 100, avgElec: 100, avgWater: 10,
  elecPrev: null, elecCurr: null, waterPrev: null, waterCurr: null, meterReplaced: false, note: null, warnings: [],
  ...over,
})
const draft = (over: Partial<ReadingDraft> = {}): ReadingDraft => ({
  elecPrev: null, elecCurr: 1100, waterPrev: null, waterCurr: 110, meterReplaced: false, note: '', ...over,
})

describe('readingProblem', () => {
  it('is fine for a normal month with prev filled from last month', () => {
    expect(readingProblem(row(), draft())).toBeNull()
  })

  it('says nothing until the current readings are typed', () => {
    expect(readingProblem(row(), draft({ elecCurr: null }))).toBeNull()
  })

  it('flags curr below prev as an error', () => {
    expect(readingProblem(row(), draft({ elecCurr: 990 }))?.level).toBe('error')
    expect(readingProblem(row(), draft({ waterCurr: 90 }))?.level).toBe('error')
  })

  it('needs prev on the first month', () => {
    expect(readingProblem(row({ autoElecPrev: null, autoWaterPrev: null, avgElec: null, avgWater: null }), draft())?.level).toBe('error')
    expect(readingProblem(row({ autoElecPrev: null, autoWaterPrev: null, avgElec: null, avgWater: null }), draft({ elecPrev: 0, waterPrev: 0 }))).toBeNull()
  })

  it('locks a changed prev unless the meter was replaced with a reason', () => {
    expect(readingProblem(row(), draft({ elecPrev: 0, elecCurr: 50 }))?.level).toBe('error')
    expect(readingProblem(row(), draft({ elecPrev: 0, elecCurr: 50, meterReplaced: true }))?.level).toBe('error')
    expect(readingProblem(row(), draft({ elecPrev: 0, elecCurr: 50, meterReplaced: true, note: 'Thay công tơ' }))).toBeNull()
  })

  it('warns when usage is over 5 times the 3-month average', () => {
    const p = readingProblem(row(), draft({ elecCurr: 1600 }))
    expect(p?.level).toBe('warning')
    expect(p?.message).toContain('điện')
    expect(readingProblem(row({ avgElec: null }), draft({ elecCurr: 1600 }))).toBeNull()
  })
})

describe('mergeDrafts', () => {
  it('keeps what was typed in other rooms when the list reloads after one save', () => {
    const typed = { 2: draft({ elecCurr: 2222 }) }
    const rows = [row({ roomId: 1, elecCurr: 1500, waterCurr: 110 }), row({ roomId: 2 }), row({ roomId: 3 })]
    const merged = mergeDrafts(typed, rows)
    expect(merged[2].elecCurr).toBe(2222)
    expect(merged[1]).toEqual(draftOf(rows[0]))
    expect(merged[3]).toEqual(draftOf(rows[2]))
  })
})
