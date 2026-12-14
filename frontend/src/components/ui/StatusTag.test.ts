import { expect, test } from 'vitest'
import { toneFor } from './StatusTag'

test('màu trạng thái cũ đổi sang tông của bộ thiết kế', () => {
  expect(['green', 'gold', 'orange', 'volcano', 'red', 'magenta', 'blue', 'purple', 'default', undefined].map(toneFor))
    .toEqual(['success', 'warning', 'warning', 'warning', 'error', 'error', 'info', 'info', 'neutral', 'neutral'])
})
