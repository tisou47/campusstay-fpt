import dayjs from 'dayjs'
import type { CheckRepeat, CheckRoomStatus, CheckRun, CheckSchedule, CheckScope } from '../api/types'
import type { Tone } from '../components/ui/StatusTag'

export const CHECK_SCOPE: Record<CheckScope, string> = { ALL: 'Tất cả phòng', OCCUPIED: 'Phòng đang có người', EMPTY: 'Phòng trống' }
export const CHECK_REPEAT: Record<CheckRepeat, string> = { ONCE: 'Một lần', WEEKLY: 'Hằng tuần', MONTHLY: 'Hằng tháng', TERMLY: 'Mỗi kỳ' }
export const SCHEDULE_STATUS: Record<CheckSchedule['status'], [string, Tone]> = {
  ACTIVE: ['Đang chạy', 'success'], PAUSED: ['Tạm dừng', 'warning'], DONE: ['Đã xong', 'neutral'],
}
export const ROOM_STATUS: Record<CheckRoomStatus, [string, Tone]> = {
  PENDING: ['Chưa kiểm', 'info'], DONE: ['Đã kiểm', 'success'], UNREACHABLE: ['Không vào được', 'warning'],
}

export const runStatus = (r: CheckRun): [string, Tone] =>
  r.status === 'SUBMITTED' ? ['Đã gửi kết quả', 'neutral'] : r.overdue ? ['Quá hạn', 'error'] : ['Đang kiểm', 'info']

export const vnDate = (d: string) => dayjs(d).format('DD/MM/YYYY')
export const runPeriod = (r: CheckRun) => `${vnDate(r.startsOn)} – ${vnDate(r.dueOn)}`
export const nextText = (s: CheckSchedule) => (s.nextOn ? vnDate(s.nextOn) : s.status === 'DONE' ? '—' : 'Chờ kỳ sau')
export const options = <K extends string>(labels: Record<K, string>) => (Object.keys(labels) as K[]).map((value) => ({ value, label: labels[value] }))
