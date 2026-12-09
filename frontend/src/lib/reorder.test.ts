import { describe, expect, test } from 'vitest'
import { reorder } from './reorder'

describe('reorder', () => {
  test('moves an item down', () => {
    expect(reorder(['a', 'b', 'c', 'd'], 0, 2)).toEqual(['b', 'c', 'a', 'd'])
  })

  test('moves an item up without touching the input', () => {
    const list = ['a', 'b', 'c']
    expect(reorder(list, 2, 0)).toEqual(['c', 'a', 'b'])
    expect(list).toEqual(['a', 'b', 'c'])
  })
})
