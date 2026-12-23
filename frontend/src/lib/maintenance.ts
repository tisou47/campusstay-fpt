import type { MaintenanceCategory, MaintenanceStatus, MaintenanceUrgency } from '../api/types'
import type { Tone } from '../components/ui/StatusTag'

export const STATUSES: MaintenanceStatus[] = ['OPEN', 'IN_PROGRESS', 'RESOLVED', 'CLOSED', 'CANCELLED']
export const CATEGORIES: MaintenanceCategory[] = ['ELECTRICAL', 'PLUMBING', 'FURNITURE', 'OTHER']
export const URGENCIES: MaintenanceUrgency[] = ['NORMAL', 'URGENT']

const STATUS: Record<string, [string, Tone]> = {
  OPEN: ['Mới', 'warning'],
  IN_PROGRESS: ['Đang xử lý', 'info'],
  RESOLVED: ['Chờ xác nhận', 'info'],
  CLOSED: ['Hoàn tất', 'success'],
  CANCELLED: ['Đã hủy', 'neutral'],
}
const CATEGORY: Record<string, string> = { ELECTRICAL: 'Điện', PLUMBING: 'Nước / vệ sinh', FURNITURE: 'Nội thất', OTHER: 'Khác' }
const URGENCY: Record<string, string> = { NORMAL: 'Thường', URGENT: 'Khẩn' }
const EVENT: Record<string, string> = {
  CREATED: 'Tạo phiếu',
  TAKEN: 'Nhận việc',
  ASSIGNED: 'Giao việc',
  NOTE: 'Ghi chú',
  RESOLVED: 'Đã sửa xong',
  CONFIRMED: 'Sinh viên xác nhận đã sửa',
  REOPENED: 'Báo chưa sửa xong',
  CANCELLED: 'Hủy phiếu',
  AUTO_CLOSED: 'Tự đóng vì quá hạn xác nhận',
  AUTO_ASSIGNED: 'Tự giao theo ca trực',
  RELEASED: 'Trả về hàng chờ',
  DAMAGE_CONFIRMED: 'Xác nhận hỏng',
  NOT_DAMAGED: 'Kiểm tra thấy không hỏng',
}

export const statusLabel = (s: string) => STATUS[s]?.[0] ?? s
export const statusTone = (s: string): Tone => STATUS[s]?.[1] ?? 'neutral'
export const categoryLabel = (c: string) => CATEGORY[c] ?? c
export const urgencyLabel = (u: string) => URGENCY[u] ?? u
export const eventLabel = (k: string) => EVENT[k] ?? k

/** "SE180001 — Nguyễn Văn A", or only the name when a room check opened the ticket. */
export const reporterText = (r: { reporterCode: string | null; reporterName: string }) =>
  r.reporterCode ? `${r.reporterCode} — ${r.reporterName}` : r.reporterName
