import { expect, test } from 'vitest'
import { shareLabels } from './invoice'

test('utility share labels follow the viewer', () => {
  expect(shareLabels('student')).toEqual({ nights: 'Số đêm của bạn', amount: 'Phần của bạn' })
  expect(shareLabels('staff')).toEqual({ nights: 'Số đêm của sinh viên', amount: 'Phần của sinh viên' })
})
