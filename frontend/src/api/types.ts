import type { Season } from '../lib/format'

export type Gender = 'MALE' | 'FEMALE'
export type RoomStatus = 'ACTIVE' | 'INACTIVE'
export type BedStatus = 'ACTIVE' | 'MAINTENANCE' | 'STAFF_ONLY'
export type TermStatus = 'DRAFT' | 'OPEN' | 'ACTIVE' | 'CLOSED'

export interface Building {
  id: number
  code: string
  name: string
  note: string | null
  active: boolean
}

export interface RoomType {
  id: number
  code: string
  name: string
  capacity: number
  hasAirConditioner: boolean
  description: string | null
  elecQuotaKwhPerBedMonth: number
  waterQuotaM3PerBedMonth: number
  active: boolean
  roomCount: number
}

export interface Bed {
  id: number
  label: string
  status: BedStatus
  note: string | null
}

export interface Room {
  id: number
  buildingId: number
  buildingCode: string
  roomTypeId: number
  roomTypeCode: string
  roomTypeName: string
  floor: number
  roomNumber: string
  displayName: string
  gender: Gender
  status: RoomStatus
  note: string | null
  beds: Bed[]
}

export interface PageResult<T> {
  items: T[]
  total: number
  page: number
  size: number
}

export interface FloorPlan {
  buildingId: number
  buildingCode: string
  buildingActive: boolean
  totalBeds: number
  activeBeds: number
  maintenanceBeds: number
  staffOnlyBeds: number
  floors: { floor: number; rooms: Room[] }[]
}

export interface Term {
  id: number
  season: Season
  year: number
  code: string
  name: string
  startDate: string
  endDate: string
  renewalOpenAt: string | null
  renewalCloseAt: string | null
  registrationOpenAt: string | null
  registrationCloseAt: string | null
  status: TermStatus
}

export interface TermPrice {
  roomTypeId: number
  roomTypeCode: string
  roomTypeName: string
  roomTypeActive: boolean
  price: number | null
}

export interface Setting {
  key: string
  type: 'MONEY' | 'DECIMAL' | 'INTEGER' | 'PERCENT'
  group: 'FINANCE' | 'REGISTRATION' | 'MATCHING'
  value: number
  min: number
  max: number
  description: string
  updatedAt: string | null
}

export const GENDER_LABEL: Record<Gender, string> = { MALE: 'Nam', FEMALE: 'Nữ' }
export const ROOM_STATUS_LABEL: Record<RoomStatus, string> = { ACTIVE: 'Hoạt động', INACTIVE: 'Ngừng hoạt động' }
export const BED_STATUS: Record<BedStatus, { label: string; color: string }> = {
  ACTIVE: { label: 'Sẵn sàng', color: 'green' },
  MAINTENANCE: { label: 'Bảo trì', color: 'orange' },
  STAFF_ONLY: { label: 'Dành cho cán bộ', color: 'blue' },
}
export const TERM_STATUS: Record<TermStatus, { label: string; color: string }> = {
  DRAFT: { label: 'Nháp', color: 'default' },
  OPEN: { label: 'Mở đăng ký', color: 'blue' },
  ACTIVE: { label: 'Đang diễn ra', color: 'green' },
  CLOSED: { label: 'Đã đóng', color: 'red' },
}

/** JSON body helper for api(). */
export function json(method: string, body?: unknown): RequestInit {
  return { method, body: body === undefined ? undefined : JSON.stringify(body) }
}
