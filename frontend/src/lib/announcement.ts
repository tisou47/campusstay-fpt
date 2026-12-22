import type { AdminAnnouncement, AnnouncementAudience, AnnouncementCategory } from '../api/types'
import type { Tone } from '../components/ui/StatusTag'

const CATEGORY: Record<AnnouncementCategory, string> = {
  REGISTRATION: 'Đăng ký phòng', FINANCE: 'Tài chính', RULES: 'Nội quy', OPERATIONS: 'Vận hành',
}
const AUDIENCE: Record<AnnouncementAudience, string> = {
  ALL: 'Mọi sinh viên', RESIDENTS: 'Sinh viên đang ở', BUILDINGS: 'Sinh viên đang ở các tòa đã chọn',
}
const STATUS: Record<AdminAnnouncement['status'], [string, Tone]> = {
  ACTIVE: ['Đang hiện', 'success'], EXPIRED: ['Hết hạn', 'neutral'], REMOVED: ['Đã gỡ', 'neutral'],
}

const options = <T extends string>(labels: Record<T, string>) => (Object.keys(labels) as T[]).map((value) => ({ value, label: labels[value] }))
export const CATEGORIES = options(CATEGORY)
export const AUDIENCES = options(AUDIENCE)

export const categoryLabel = (c: AnnouncementCategory) => CATEGORY[c] ?? c
export const audienceText = (a: AdminAnnouncement) =>
  a.audience === 'BUILDINGS' ? `Tòa ${a.buildingCodes.join(', ')}` : AUDIENCE[a.audience]
export const statusLabel = (s: AdminAnnouncement['status']) => STATUS[s][0]
export const statusTone = (s: AdminAnnouncement['status']) => STATUS[s][1]
