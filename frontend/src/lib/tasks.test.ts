import { describe, expect, it } from 'vitest'
import { bookingStatusLabel, taskTypeLabel, validDoorCode } from './tasks'

describe('bookingStatusLabel', () => {
  it('names the two check-out steps of slice 13', () => {
    expect(bookingStatusLabel('CHECKOUT_PENDING')).toBe('Chờ kiểm tra trả phòng')
    expect(bookingStatusLabel('CHECKOUT_REVIEW')).toBe('Chờ sinh viên xác nhận')
  })

  it('keeps the existing labels', () => {
    expect(bookingStatusLabel('CHECKED_IN')).toBe('Đang ở')
    expect(bookingStatusLabel('NO_SHOW')).toBe('Không đến')
  })
})

describe('taskTypeLabel', () => {
  it('names each task type', () => {
    expect(taskTypeLabel('ROOM_CHECK')).toBe('Kiểm tra phòng và đổi mã cửa')
    expect(taskTypeLabel('DOOR_CODE')).toBe('Nhập/đổi mã cửa')
  })
})

describe('validDoorCode', () => {
  it('takes 4 to 8 digits only', () => {
    expect(['4821', '12345678'].map(validDoorCode)).toEqual([true, true])
    expect(['482', '123456789', '48a1', ' 4821'].map(validDoorCode)).toEqual([false, false, false, false])
  })
})
