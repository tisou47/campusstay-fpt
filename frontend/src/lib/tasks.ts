import { BOOKING_STATUS, type BookingStatus, type TaskType } from '../api/types'
import { formatZoned } from './format'

/** One label for a booking status on every screen (slice 13 adds the two check-out steps to BOOKING_STATUS). */
export function bookingStatusLabel(status: string): string {
  return BOOKING_STATUS[status as BookingStatus]?.label ?? status
}

const TASK_TYPE: Record<TaskType, string> = {
  ROOM_CHECK: 'Kiểm tra phòng và đổi mã cửa',
  DOOR_CODE: 'Nhập/đổi mã cửa',
  DISPUTE: 'Khiếu nại bảng kê',
  OVERSTAY_CONTACT: 'Liên hệ sinh viên quá hạn trả phòng',
}

export function taskTypeLabel(type: string): string {
  return TASK_TYPE[type as TaskType] ?? type
}

/** An instant in the business zone, "11/12/2026 10:00". */
export function vnTime(iso: string): string {
  return formatZoned(iso, 'Asia/Ho_Chi_Minh')
}

/** A room's door code: 4 to 8 digits (same rule as the backend). */
export function validDoorCode(code: string): boolean {
  return /^\d{4,8}$/.test(code)
}
