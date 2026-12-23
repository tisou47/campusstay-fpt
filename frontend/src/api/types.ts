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
  elecQuotaKwhPerRoomTerm: number
  waterQuotaM3PerRoomTerm: number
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
  round2OpenAt: string | null
  round2CloseAt: string | null
  round2MoveInOn: string | null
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
  type: 'MONEY' | 'DECIMAL' | 'INTEGER' | 'PERCENT' | 'TEXT'
  group: 'FINANCE' | 'REGISTRATION' | 'MATCHING' | 'STUDENTS' | 'SELF_SERVICE'
  value: number | string
  min: number | null
  max: number | null
  description: string
  updatedAt: string | null
}

export type AcademicStatus = 'ACTIVE' | 'RESERVED' | 'DROPPED'

export interface Student {
  id: number
  studentCode: string
  email: string
  fullName: string
  gender: Gender
  cohort: string
  major: string
  academicStatus: AcademicStatus
  surveyDone: boolean
  lifestyle: Record<string, number> | null
  lifestyleUpdatedAt: string | null
  importedAt: string | null
  /** Anonymised at the student's request: shown, never edited again. */
  erased: boolean
}

export interface SurveyQuestion {
  id: number
  code: string
  text: string
  lowLabel: string
  highLabel: string
  weight: number
  sortOrder: number
  active: boolean
}

export interface SurveyView {
  questions: SurveyQuestion[]
  answers: Record<string, number> | null
  updatedAt: string | null
  missing: string[]
}

export interface ImportIssue {
  row: number
  column: string
  value: string
  message: string
}

export interface ImportReport {
  total: number
  created: number
  updated: number
  unchanged: number
  errors: ImportIssue[]
  warnings: ImportIssue[]
}

export const ACADEMIC_STATUS: Record<AcademicStatus, { label: string; color: string }> = {
  ACTIVE: { label: 'Đang học', color: 'green' },
  RESERVED: { label: 'Bảo lưu', color: 'orange' },
  DROPPED: { label: 'Thôi học', color: 'red' },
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

export type ApplicationStatus =
  | 'PENDING_PAYMENT'
  | 'PAID_WAITING_ALLOCATION'
  | 'ALLOCATED'
  | 'LATE_PAYMENT_HOLD'
  | 'EXPIRED'
  | 'CANCELLED'
export type ApplicationType = 'RENEWAL' | 'NEW'

export interface GroupMember {
  studentCode: string
  fullName: string
  leader: boolean
  status: ApplicationStatus
}

export interface RoommateGroup {
  code: string
  leader: boolean
  members: GroupMember[]
}

/** `status` is the effective one: a hold past its deadline reads EXPIRED. */
export interface Application {
  id: number
  studentId: number
  studentCode: string
  fullName: string
  gender: Gender
  termId: number
  termName: string
  type: ApplicationType
  roomTypeId: number
  roomTypeCode: string
  roomTypeName: string
  price: number | null
  bedLabel: string | null
  status: ApplicationStatus
  holdExpiresAt: string
  paidAt: string | null
  createdAt: string
  groupCode: string | null
  cancelReason: string | null
  cancelledAt: string | null
  note: string | null
  group: RoommateGroup | null
  /** Round-2 move-in day; null in round 1. */
  moveInOn: string | null
}

export interface RenewalInfo {
  eligible: boolean
  bedLabel: string
  roomTypeId: number
  roomTypeName: string
  price: number | null
  reason: string | null
}

export interface RoomTypeOption {
  id: number
  code: string
  name: string
  capacity: number
  hasAirConditioner: boolean
  description: string | null
  price: number
  remaining: number
}

export interface Registration {
  now: string
  term: Term | null
  phase: 'RENEWAL' | 'REGISTRATION' | 'CLOSED'
  phaseClosesAt: string | null
  nextOpensAt: string | null
  eligible: boolean
  renewal: RenewalInfo | null
  roomTypes: RoomTypeOption[]
  current: Application | null
  surveyDone: boolean
  creditScore: number
  creditMinToRegister: number
  /** Set while round 2 is the open window: prices count from this day. */
  moveInOn: string | null
}

export interface Violation {
  id: number
  occurredOn: string
  content: string
  points: number
  recordedBy: string
  recordedAt: string
  cancelled: boolean
  cancelledBy: string | null
  cancelledAt: string | null
  cancelReason: string | null
}

export interface Credit {
  score: number
  start: number
  minToRegister: number
  violations: Violation[]
}

export interface QuotaRow {
  roomTypeId: number
  roomTypeCode: string
  roomTypeName: string
  gender: Gender
  capacity: number
  booked: number
  holding: number
  paidWaiting: number
  remaining: number
}

export const APPLICATION_STATUS: Record<ApplicationStatus, { label: string; color: string }> = {
  PENDING_PAYMENT: { label: 'Đang giữ chỗ, chờ thanh toán', color: 'orange' },
  PAID_WAITING_ALLOCATION: { label: 'Đã thanh toán, chờ xếp phòng', color: 'blue' },
  ALLOCATED: { label: 'Đã có giường', color: 'green' },
  LATE_PAYMENT_HOLD: { label: 'Trả muộn, chờ xử lý', color: 'purple' },
  EXPIRED: { label: 'Hết hạn giữ chỗ', color: 'default' },
  CANCELLED: { label: 'Đã hủy', color: 'red' },
}
export const APPLICATION_TYPE: Record<ApplicationType, string> = { RENEWAL: 'Gia hạn', NEW: 'Đăng ký mới' }

export type InvoiceStatus = 'UNPAID' | 'PARTIALLY_PAID' | 'PAID' | 'CANCELLED'
export type TransactionResult = 'MATCHED' | 'UNDERPAID' | 'OVERPAID' | 'LATE' | 'UNMATCHED'

export interface InvoiceLine {
  lineType: 'ROOM_FEE' | 'DEPOSIT' | 'DAMAGE' | 'ROOM_DIFF' | 'UTILITY' | 'OVERSTAY'
  description: string
  amount: number
}

/** How to pay what is still owed; null once nothing is owed or the invoice is cancelled. */
export interface PaymentInfo {
  bankBin: string
  accountNo: string
  accountName: string
  content: string
  amount: number
  qrUrl: string
}

export interface PaymentTransaction {
  id: number
  gateway: string
  gatewayTxId: string
  amount: number
  content: string
  receivedAt: string
  invoiceId: number | null
  invoiceCode: string | null
  studentCode: string | null
  fullName: string | null
  result: TransactionResult
  note: string | null
  refundDue: number
  refundedAmount: number
  refundedAt: string | null
  refundNote: string | null
  matchedAt: string | null
  createdAt: string
}

/** One bank statement compared with the transfers recorded here. `firstDay`, `lastDay`: money in seen in the file. */
export interface ReconciliationRun {
  id: number
  fromDay: string
  toDay: string
  fileName: string
  firstDay: string | null
  lastDay: string | null
  matched: number
  /** Matched transfers that whoever compared had recorded by hand. */
  ownMatched: number
  outgoing: number
  outside: number
  missing: number
  notInBank: number
  amountDiffers: number
  open: number
  createdBy: string
  createdAt: string
}

export type ReconciliationKind = 'MISSING' | 'NOT_IN_BANK' | 'AMOUNT_DIFFERS'
export type ReconciliationStatus = 'OPEN' | 'RECORDED' | 'CLOSED' | 'REPLACED'

/** A difference. `own`: the reader typed this transfer in by hand, so someone else closes it. */
export interface ReconciliationItem {
  id: number
  kind: ReconciliationKind
  status: ReconciliationStatus
  day: string
  bankDay: string | null
  bankReference: string | null
  bankAmount: number | null
  bankContent: string | null
  transaction: PaymentTransaction | null
  recordedBy: string | null
  own: boolean
  suggestedInvoiceId: number | null
  suggestedInvoiceCode: string | null
  note: string | null
  decidedBy: string | null
  decidedAt: string | null
}

export interface ReconciliationDetail {
  run: ReconciliationRun
  items: ReconciliationItem[]
}

export interface Invoice {
  id: number
  code: string
  studentId: number
  studentCode: string
  fullName: string
  termId: number
  termName: string
  applicationId: number | null
  kind: string
  amount: number
  paidAmount: number
  remaining: number
  status: InvoiceStatus
  dueAt: string | null
  paidAt: string | null
  createdAt: string
  lines: InvoiceLine[]
  payment: PaymentInfo | null
  transactions: PaymentTransaction[]
  simulateEnabled: boolean
  note: string | null
  utility: UtilityDetail[]
  /** The newest "I have transferred"; money or the manager closes it. */
  report: PaymentReport | null
  canReport: boolean
}

export interface PaymentReport {
  status: 'WAITING' | 'RECEIVED' | 'REJECTED'
  amount: number
  transferredOn: string
  reference: string | null
  rejectReason: string | null
  createdAt: string
  decidedAt: string | null
}

/** A row of the manager's list; `suggestions`: unmatched transfers that may be it. */
export interface PaymentReportRow extends PaymentReport {
  id: number
  invoiceId: number
  invoiceCode: string
  studentCode: string
  fullName: string
  remaining: number
  holdExpiresAt: string | null
  suggestions: PaymentTransaction[]
}

export const INVOICE_STATUS: Record<InvoiceStatus, { label: string; color: string }> = {
  UNPAID: { label: 'Chưa thanh toán', color: 'orange' },
  PARTIALLY_PAID: { label: 'Đã trả một phần', color: 'gold' },
  PAID: { label: 'Đã thanh toán', color: 'green' },
  CANCELLED: { label: 'Đã hủy', color: 'default' },
}

// A cancelled invoice that still took money: all of it is being refunded (slice 11, bug 27).
export const invoiceStatusLabel = (status: InvoiceStatus, paidAmount = 0) =>
  status === 'CANCELLED' && paidAmount > 0 ? 'Đã hủy — hoàn tiền' : INVOICE_STATUS[status].label
export const TRANSACTION_RESULT: Record<TransactionResult, { label: string; color: string }> = {
  MATCHED: { label: 'Khớp', color: 'green' },
  UNDERPAID: { label: 'Trả thiếu', color: 'gold' },
  OVERPAID: { label: 'Trả thừa', color: 'blue' },
  LATE: { label: 'Trả trễ', color: 'purple' },
  UNMATCHED: { label: 'Không khớp', color: 'red' },
}

/** GET /clock: business time; demo = time travel is on (demo profile). */
export interface ClockInfo {
  now: string
  zone: string
  demo: boolean
  offsetSeconds: number
}

/** What one run of the jobs did (date: the day a daily job ran for). */
export interface JobReport {
  from: string
  to: string
  skipped: boolean
  items: { job: string; date: string | null; summary: string }[]
}

// ---- Lát 6: xếp phòng ----

export type BatchStatus = 'PREVIEW' | 'COMMITTED' | 'DISCARDED' | 'STALE'

export const BATCH_STATUS: Record<BatchStatus, { label: string; color: string }> = {
  PREVIEW: { label: 'Xem trước', color: 'blue' },
  COMMITTED: { label: 'Đã xác nhận', color: 'green' },
  DISCARDED: { label: 'Đã bỏ', color: 'default' },
  STALE: { label: 'Đã cũ', color: 'orange' },
}

export interface PairScore {
  otherStudentId: number
  total: number
  lifestyle: number
  sameCohort: boolean
  sameMajor: boolean
}

export interface Placement {
  applicationId: number
  studentId: number
  bedSpaceId: number
  roomId: number
  score: number | null
  reason: string
  pairs: PairScore[]
}

export interface Unplaced {
  applicationId: number
  studentId: number
  code: 'GROUP_TOO_LARGE' | 'NO_BED'
  message: string
}

export interface AllocationReport {
  freeBedsBefore: number
  toPlace: number
  placed: number
  occupancyRate: number
  avgScore: number | null
  partialRooms: number
  groupsKept: number
  groupsSplit: number
  groupsException: number
}

export interface AllocationRoom {
  roomId: number
  label: string
  occupantIds: number[]
  newcomerIds: number[]
  avgScore: number | null
}

export interface StudentInfo {
  studentCode: string
  fullName: string
  cohort: string
  major: string
  /** Answered the survey; null in a preview saved before slice 32. */
  surveyed?: boolean | null
}

/** `studentIds`: who "Bạn 1", "Bạn 2"… are. `explanation`: null when the AI gave none. */
export interface RoomExplanationView {
  studentIds: number[]
  explanation: { tomTat: string; diemHop: string[]; canLuuY: string[] } | null
}

export interface AllocationCluster {
  roomTypeId: number
  roomTypeCode: string
  roomTypeName: string
  gender: Gender
  report: AllocationReport
  placements: Placement[]
  exceptions: Unplaced[]
  rooms: AllocationRoom[]
  students: Record<string, StudentInfo>
  bedLabels: Record<string, string>
}

export interface AllocationBatch {
  id: number
  termId: number
  roomTypeId: number | null
  gender: Gender | null
  options: { splitOversizedGroups: boolean }
  status: BatchStatus
  createdBy: string | null
  createdAt: string
  committedBy: string | null
  committedAt: string | null
  bookingCount: number
  exceptionCount: number
  result: { clusters: AllocationCluster[] } | null
}

export interface AssignableBed {
  bedSpaceId: number
  label: string
  roomId: number
  occupants: number
}

export interface Roommate {
  fullName: string
  studentCode: string
  cohort: string
  major: string
}

export interface MyRoom {
  termId: number | null
  termName: string | null
  status: 'ALLOCATED' | 'WAITING' | 'NONE'
  buildingName: string | null
  roomNumber: string | null
  floor: number | null
  bedLabel: string | null
  roomTypeName: string | null
  roommates: Roommate[]
  bookingStatus: BookingStatus | null
  checkInDate: string | null
  history: StayHistory[]
}

/** One booking of GET /me/stays: only what the student home and room pages read. */
export interface MyStay {
  bookingId: number
  termName: string
  status: BookingStatus
  checkInAllowed: boolean
  moveInOn: string
  checkInDeadline: string | null
  /** Null unless the booking is ASSIGNED. */
  lateCheckIn: LateCheckIn | null
  /** Null unless a decision to leave the dorm is in force. */
  termination: { reason: TerminationReason; note: string; leaveBy: string; overdue: boolean } | null
}

// ---- Slice 7: check-in/out, transfers, refunds ----

export type BookingStatus = 'ASSIGNED' | 'CHECKED_IN' | 'OVERSTAY' | 'CHECKOUT_PENDING' | 'CHECKOUT_REVIEW' | 'CHECKED_OUT' | 'TRANSFERRED'
  | 'CANCELLED' | 'NO_SHOW'

export const BOOKING_STATUS: Record<BookingStatus, { label: string; color: string }> = {
  ASSIGNED: { label: 'Đã xếp, chưa nhận phòng', color: 'blue' },
  CHECKED_IN: { label: 'Đang ở', color: 'green' },
  OVERSTAY: { label: 'Quá hạn trả phòng', color: 'magenta' },
  CHECKOUT_PENDING: { label: 'Chờ kiểm tra trả phòng', color: 'gold' },
  CHECKOUT_REVIEW: { label: 'Chờ sinh viên xác nhận', color: 'orange' },
  CHECKED_OUT: { label: 'Đã trả phòng', color: 'default' },
  TRANSFERRED: { label: 'Đã đổi phòng', color: 'purple' },
  CANCELLED: { label: 'Đã hủy', color: 'red' },
  NO_SHOW: { label: 'Không đến', color: 'volcano' },
}

export interface StayHistory {
  bookingId: number
  room: string
  status: BookingStatus
  checkInDate: string | null
  checkOutDate: string | null
  note: string | null
}

export interface Booking {
  id: number
  studentId: number
  studentCode: string
  fullName: string
  gender: Gender
  academicStatus: 'ACTIVE' | 'RESERVED' | 'DROPPED'
  termId: number
  termName: string
  termStatus: string
  startDate: string
  endDate: string
  status: BookingStatus
  checkInDate: string | null
  checkOutDate: string | null
  bedSpaceId: number
  buildingCode: string
  roomNumber: string
  bedLabel: string
  roomTypeId: number
  roomTypeName: string
  previousBookingId: number | null
  note: string | null
  /** Of the decision to leave the dorm on this stay, not cancelled; null without one. */
  terminationReason: TerminationReason | null
  leaveBy: string | null
}

export interface InspectionItem {
  id: number
  code: string
  name: string
  sortOrder: number
  active: boolean
  damagePrice: number
  scope: 'PERSONAL' | 'SHARED'
  category: string
}

export type Condition = 'OK' | 'DAMAGED' | 'MISSING'

/** One line of a record form: what the bed or its room holds, and what the register says about it now. */
export interface RecordLine {
  assetId: number
  code: string
  name: string
  category: string
  scope: 'PERSONAL' | 'SHARED'
  damagePrice: number
  condition: Condition
}

/** `bedLabel` null: shared by the room. */
export interface RoomAsset {
  id: number
  code: string
  roomId: number
  roomLabel: string
  bedLabel: string | null
  itemId: number
  itemCode: string
  itemName: string
  category: string
  scope: 'PERSONAL' | 'SHARED'
  condition: Condition
  openRequestId: number | null
  openRequestCode: string | null
  createdAt: string
}

/** What a student may report as broken: a thing of their bed, or one the room shares. */
export interface MyAsset {
  id: number
  code: string
  name: string
  scope: 'PERSONAL' | 'SHARED'
  condition: Condition
  requestCategory: MaintenanceCategory
}

export interface AssetEvent {
  at: string
  actorLabel: string
  kind: 'ADDED' | 'CONDITION' | 'REMOVED'
  fromCondition: Condition | null
  toCondition: Condition | null
  source: 'MANUAL' | 'INSPECTION' | 'MAINTENANCE' | 'CHECK'
  sourceId: number | null
  note: string | null
}

export const CONDITION: Record<Condition, { label: string; color: string }> = {
  OK: { label: 'OK', color: 'green' },
  DAMAGED: { label: 'Hỏng', color: 'orange' },
  MISSING: { label: 'Mất', color: 'red' },
}

export interface RecordItem {
  code: string
  name: string
  condition: Condition
  note: string | null
  damagePrice: number
}

export interface InspectionRecord {
  id: number
  bookingId: number
  kind: 'CHECK_IN' | 'CHECK_OUT'
  items: RecordItem[]
  photoIds: string[]
  note: string | null
  createdAt: string
  submittedByRole: 'STUDENT' | 'STAFF' | 'AUTO'
  autoAccepted: boolean
  itemPhotos: Record<string, string[]>
}

export interface Settlement {
  bookingId: number
  bookingStatus: BookingStatus
  depositAmount: number
  defaultDamage: number
  damageAmount: number
  unpaidUtilityAmount: number
  roomRefundAmount: number
  refundAmount: number
  damageInvoiceAmount: number
  damageInvoiceId: number | null
  continuing: boolean
  changedItems: string[]
  overstayDays?: number | null
  overstayAmount?: number | null
  overstayInvoiceAmount?: number | null
  overstayInvoiceId?: number | null
  /** Lát 23: null when no day of the term was left. */
  leaveReason?: LeaveReason | null
}

export type LeaveReason = 'VOLUNTARY' | 'DISCIPLINE' | 'SCHOOL'

export interface TransferTarget {
  bedSpaceId: number
  label: string
  roomTypeId: number
  roomTypeName: string
  price: number
  occupants: number
  diff: number
}

export interface TransferResult {
  booking: Booking
  diff: number
  roomDiffInvoiceId: number | null
}

export interface UpcomingNoShow {
  booking: Booking
  deadline: string
  lateCheckIn: LateCheckIn | null
}

export const REFUND_KIND: Record<string, string> = {
  TRANSFER: 'Tiền chuyển khoản',
  ROOM_FEE: 'Tiền phòng',
  DEPOSIT: 'Tiền cọc',
  ROOM_DIFF: 'Chênh lệch giá phòng',
}

export interface RefundQueueItem {
  source: 'TRANSACTION' | 'REFUND'
  id: number
  studentCode: string | null
  fullName: string | null
  kind: string
  amount: number
  reason: string
  createdAt: string
  bankBin: string | null
  accountNo: string | null
  holderName: string | null
  missingAccount: boolean
  /** Lát 26 dòng 82: in a bank file and not yet marked sent (REFUND lines only). */
  exported: boolean
  /** Lát 27 dòng 64: the original amount owed; `amount` is what is still left. */
  refundDue: number
  refundedAmount: number
}

export interface Refund {
  id: number
  studentId: number
  studentCode: string
  fullName: string
  bookingId: number | null // null: cọc hoàn bởi V20 khi chưa có đơn ở (lát 23)
  kind: string
  amount: number
  reason: string
  createdAt: string
  refundedAt: string | null
  refundRef: string | null
  refundNote: string | null
}

// ---- Slice 8: utilities ----

/** One room of a UTILITY invoice: how the student's amount was computed. */
export interface UtilityDetail {
  room: string
  elecUsed: number
  elecQuota: number
  elecExcess: number
  elecPrice: number
  waterUsed: number
  waterQuota: number
  waterExcess: number
  waterPrice: number
  roomTotal: number
  nights: number
  roomNights: number
  amount: number
}

export type UtilityPeriodStatus = 'OPEN' | 'ISSUED'

/** ISSUED: issued the old monthly way, before lát 24. */
export const UTILITY_PERIOD_STATUS: Record<UtilityPeriodStatus, { label: string; color: string }> = {
  OPEN: { label: 'Đang nhập chỉ số', color: 'blue' },
  ISSUED: { label: 'Đã phát hành theo tháng', color: 'green' },
}

export type UtilityRunStatus = 'OPEN' | 'PREVIEWED' | 'ISSUED'

export const UTILITY_RUN_STATUS: Record<UtilityRunStatus, { label: string; color: string }> = {
  OPEN: { label: 'Chưa xem trước', color: 'blue' },
  PREVIEWED: { label: 'Đã xem trước', color: 'gold' },
  ISSUED: { label: 'Đã phát hành', color: 'green' },
}

export interface RoomRef {
  roomId: number
  buildingCode: string
  roomNumber: string
}

export interface UtilityPeriod {
  id: number
  month: string
  status: UtilityPeriodStatus
  /** The term the month belongs to (lát 24), null for none. */
  termName: string | null
  /** Readings can no longer change: the month or its term was issued. */
  locked: boolean
}

/** A term's utility run (lát 24): its months, then the figures of the last preview. */
export interface UtilityRun {
  id: number
  termId: number
  termName: string
  months: string[]
  status: UtilityRunStatus
  splitMode: 'NIGHTS' | 'EQUAL' | null
  elecPrice: number | null
  waterPrice: number | null
  previewedAt: string | null
  issuedAt: string | null
  totalAmount: number
  roomsOver: number
  invoiceCount: number
  emptyRoomsWithUsage: RoomRef[]
}

export interface ReadingRow {
  roomId: number
  buildingCode: string
  roomNumber: string
  required: boolean
  nights: number
  autoElecPrev: number | null
  autoWaterPrev: number | null
  avgElec: number | null
  avgWater: number | null
  elecPrev: number | null
  elecCurr: number | null
  waterPrev: number | null
  waterCurr: number | null
  meterReplaced: boolean
  note: string | null
  warnings: string[]
}

export interface ReadingCsvReport {
  total: number
  saved: number
  errors: ImportIssue[]
  warnings: ImportIssue[]
}

export interface UtilityRoomResult {
  roomId: number
  buildingCode: string
  roomNumber: string
  days: number
  totalNights: number
  elecUsed: number
  waterUsed: number
  elecQuota: number
  waterQuota: number
  elecExcess: number
  waterExcess: number
  elecPrice: number
  waterPrice: number
  elecAmount: number
  waterAmount: number
  total: number
}

export interface UtilityShare {
  bookingId: number
  studentId: number
  studentCode: string
  fullName: string
  nights: number
  amount: number
  invoiceId: number | null
}

// ---- Lát 9: Tổng quan (dashboard) ----

export interface TermRef {
  id: number
  name: string
  status: TermStatus
}

/** rate: (checkedIn + assigned) / usableBeds in %, one decimal. */
export interface OccupancyBucket {
  key: string
  label: string
  gender: Gender | null
  usableBeds: number
  checkedIn: number
  assigned: number
  vacant: number
  maintenanceBeds: number
  staffOnlyBeds: number
  rate: number
}

export interface Occupancy {
  term: TermRef | null
  total: OccupancyBucket
  buildings: OccupancyBucket[]
  roomTypes: OccupancyBucket[]
}

export interface ApplicationsSummary {
  term: TermRef | null
  byStatus: Record<ApplicationStatus, number>
  quota: QuotaRow[]
}

export interface TodoItem {
  key: string
  label: string
  count: number
  link: string
}

export type RevenueKind = 'ROOM_FEE' | 'UTILITY' | 'DAMAGE' | 'ROOM_DIFF' | 'OVERSTAY'

export const REVENUE_KIND: Record<RevenueKind, string> = {
  ROOM_FEE: 'Tiền phòng',
  UTILITY: 'Điện nước',
  DAMAGE: 'Bồi thường hư hỏng',
  ROOM_DIFF: 'Chênh lệch đổi phòng',
  OVERSTAY: 'Tiền ở quá hạn',
}

export interface Revenue {
  term: TermRef | null
  total: number
  byKind: Record<RevenueKind, number>
  months: { month: string; amount: number }[]
  pendingRefund: number
}

export type DebtKind = 'REGISTRATION' | 'UTILITY' | 'DAMAGE' | 'ROOM_DIFF' | 'OVERSTAY'

export const DEBT_KIND: Record<DebtKind, string> = {
  REGISTRATION: 'Tiền phòng',
  UTILITY: 'Điện nước',
  DAMAGE: 'Bồi thường hư hỏng',
  ROOM_DIFF: 'Chênh lệch đổi phòng',
  OVERSTAY: 'Tiền ở quá hạn',
}

export interface Debtor {
  studentId: number
  studentCode: string
  fullName: string
  invoiceCount: number
  amount: number
  oldestOverdueDays: number | null
  staying: boolean
}

export interface DebtSummary {
  total: number
  overdue: number
  notDue: number
  byKind: Record<DebtKind, number>
  debtors: PageResult<Debtor>
}

// ---- slice 13: staff tasks, door codes, check-out review

export type TaskType = 'ROOM_CHECK' | 'DOOR_CODE' | 'DISPUTE' | 'OVERSTAY_CONTACT'

export interface StaffTask {
  id: number
  type: TaskType
  roomId: number
  roomLabel: string
  buildingId: number
  buildingCode: string
  bookingId: number | null
  studentCode: string | null
  fullName: string | null
  dueAt: string
  overdue: boolean
  status: 'OPEN' | 'DONE'
  inspectedAt: string | null
  doorCodeChangedAt: string | null
  doneAt: string | null
  doneBy: number | null
}

export interface DoorCodeStatus {
  hasCode: boolean
  updatedAt: string | null
  updatedByName: string | null
}

export interface CheckoutReview {
  items: RecordItem[]
  photoIds: string[]
  damageAmount: number | null
  damageReason: string | null
  statement: Settlement
  dueAt: string
  reviewedAt: string
  /** Lát 26 dòng 67: staff photos by item code. */
  itemPhotos: Record<string, string[]>
}

export interface ReviewDetail {
  booking: Booking
  checkIn: InspectionRecord | null
  checkOut: InspectionRecord | null
  review: CheckoutReview | null
}

// ---- slice 14: damage charges and disputes

export type ChargeStatus = 'PENDING' | 'DISPUTED' | 'DECIDED' | 'ISSUED' | 'WAIVED'

export interface ChargeShare {
  bookingId: number
  studentId: number
  studentCode: string
  fullName: string
  amount: number
  invoiceId: number | null
  leaver: boolean
}

export interface DamageCharge {
  id: number
  itemCode: string
  itemName: string
  scope: 'PERSONAL' | 'SHARED'
  total: number
  status: ChargeStatus
  decisionReason: string | null
  shares: ChargeShare[]
}

export interface DisputeEntry {
  bookingId: number
  studentCode: string
  fullName: string
  reason: string
  createdAt: string
}

export interface PhotoMeta {
  sha256: string | null
  capturedAt: string | null
}

export interface DisputeDetail {
  review: ReviewDetail
  charges: DamageCharge[]
  disputes: DisputeEntry[]
  photos: Record<string, PhotoMeta>
}

export type DecisionAction = 'KEEP' | 'REDUCE' | 'WAIVE'

export interface AuditEntry {
  id: number
  occurredAt: string
  actor: string | null
  actorRoles: string | null
  action: string
  targetType: string
  targetId: string
  before: unknown
  after: unknown
  reason: string | null
}

export interface AuditCheck {
  id: number
  checkedAt: string
  checkedBy: string | null
  rowCount: number
  lastId: number | null
  lastHash: string | null
  photoCount: number
  oldPhotoCount: number
  passed: boolean
  brokenId: number | null
  errorKind: 'CONTENT' | 'LINK' | 'TAIL' | 'PHOTO' | null
  badPhotos: { photoId: string; auditId: number; problem: 'MISSING' | 'CHANGED' }[]
}

// ---- Sửa chữa (spec 2026-12-22-bao-tri) ----

export type MaintenanceStatus = 'OPEN' | 'IN_PROGRESS' | 'RESOLVED' | 'CLOSED' | 'CANCELLED'
export type MaintenanceCategory = 'ELECTRICAL' | 'PLUMBING' | 'FURNITURE' | 'OTHER'
export type MaintenanceUrgency = 'NORMAL' | 'URGENT'
export type MaintenanceAction = 'CANCEL' | 'CONFIRM' | 'REOPEN' | 'TAKE' | 'ASSIGN' | 'NOTE' | 'RESOLVE' | 'CONFIRM_DAMAGE' | 'NOT_DAMAGED'

export interface MaintenanceRequest {
  id: number
  code: string
  roomId: number
  roomLabel: string
  buildingId: number
  category: MaintenanceCategory
  urgency: MaintenanceUrgency
  status: MaintenanceStatus
  description: string
  assigneeId: number | null
  assigneeEmail: string | null
  /** Null when a room check opened the ticket; the name then says "Cán bộ KTX". */
  reporterCode: string | null
  reporterName: string
  createdAt: string
  resolvedAt: string | null
  confirmBy: string | null
  assetId: number | null
  assetCode: string | null
  assetName: string | null
  checkRunCode: string | null
}

export interface MaintenanceEvent {
  at: string
  actorLabel: string
  kind: string
  note: string | null
}

export interface MaintenanceDetail {
  request: MaintenanceRequest
  staffMayEnter: boolean
  photoIds: string[]
  events: MaintenanceEvent[]
  actions: MaintenanceAction[]
}

// ---- Kiểm tra phòng định kỳ (spec 2026-12-23-kiem-tra-phong) ----

export type CheckScope = 'ALL' | 'OCCUPIED' | 'EMPTY'
export type CheckRepeat = 'ONCE' | 'WEEKLY' | 'MONTHLY' | 'TERMLY'
export type CheckRunStatus = 'OPEN' | 'SUBMITTED'
export type CheckRoomStatus = 'PENDING' | 'DONE' | 'UNREACHABLE'

/** `nextOn` null: done, or waiting for the next term. */
export interface CheckSchedule {
  id: number
  name: string
  buildingId: number
  buildingCode: string
  scope: CheckScope
  repeat: CheckRepeat
  firstOn: string
  nextOn: string | null
  days: number
  status: 'ACTIVE' | 'PAUSED' | 'DONE'
  openRunId: number | null
  openRunCode: string | null
}

export interface CheckRun {
  id: number
  code: string
  scheduleId: number
  scheduleName: string
  buildingCode: string
  startsOn: string
  dueOn: string
  status: CheckRunStatus
  overdue: boolean
  followUpOfCode: string | null
  rooms: number
  done: number
  unreachable: number
  broken: number
}

export interface CheckRoom {
  roomId: number
  roomLabel: string
  floor: number
  status: CheckRoomStatus
  broken: number
  checkedAt: string | null
  checkedBy: string | null
}

export interface CheckRunDetail {
  run: CheckRun
  rooms: CheckRoom[]
}

/** `before`: what the register says now, or said before the check once the run is submitted. */
export interface CheckLine {
  assetId: number
  assetCode: string
  itemName: string
  bedLabel: string | null
  before: Condition
  condition: Condition
  note: string | null
  requestId: number | null
  requestCode: string | null
}

export interface CheckRoomForm {
  room: CheckRoom
  lines: CheckLine[]
  note: string | null
  photoIds: string[]
}

// ---- Đổi phòng (spec 2026-12-22-doi-phong) ----

export type RoomChangeKind = 'MOVE' | 'SWAP'
export type RoomChangeStatus = 'INVITED' | 'PENDING' | 'APPROVED' | 'REJECTED' | 'DECLINED' | 'EXPIRED' | 'CANCELLED'

export interface RoomChangeRequest {
  id: number
  code: string
  kind: RoomChangeKind
  status: RoomChangeStatus
  studentCode: string
  studentName: string
  bedLabel: string
  roomTypeName: string
  partnerCode: string | null
  /** Null for the sender until the invited student agrees; so is the bed. */
  partnerName: string | null
  partnerBedLabel: string | null
  wantedRoomTypeId: number | null
  wantedRoomTypeName: string | null
  reason: string
  respondBy: string | null
  decisionNote: string | null
  createdAt: string
  decidedAt: string | null
}

export interface RoomChangeItem {
  request: RoomChangeRequest
  incoming: boolean
  actions: ('CANCEL' | 'ACCEPT' | 'DECLINE')[]
}

export interface RoomTypeDiff {
  roomTypeId: number
  name: string
  price: number | null
  diff: number
}

export interface RoomChangeOptions {
  canSend: boolean
  blockedReason: string | null
  roomTypes: RoomTypeDiff[]
}

export interface RoomChangeDetail {
  request: RoomChangeRequest
  bookingId: number
  targets: TransferTarget[]
}

export type TerminationReason = 'DISCIPLINE' | 'SCHOOL'

/** A decision that a student living here must leave by the end of `leaveBy`. */
export interface TerminationDecision {
  id: number
  bookingId: number
  studentCode: string
  fullName: string
  termName: string
  room: string
  bedLabel: string
  reason: TerminationReason
  note: string
  leaveBy: string
  status: 'OPEN' | 'OVERDUE' | 'LEAVING' | 'LEFT' | 'CANCELLED'
  createdBy: string
  createdAt: string
  cancelledBy: string | null
  cancelledAt: string | null
  cancelReason: string | null
}

/** A later term's application that the decision cancels. */
export interface TerminationNextTerm {
  applicationId: number
  termName: string
  refund: number
}

export type AnnouncementCategory = 'REGISTRATION' | 'FINANCE' | 'RULES' | 'OPERATIONS'
export type AnnouncementAudience = 'ALL' | 'RESIDENTS' | 'BUILDINGS'

/** A post on the bảng tin, as the manager sees it. */
export interface AdminAnnouncement {
  id: number
  category: AnnouncementCategory
  audience: AnnouncementAudience
  buildingCodes: string[]
  title: string
  body: string
  pinned: boolean
  status: 'ACTIVE' | 'EXPIRED' | 'REMOVED'
  createdBy: string
  createdAt: string
  /** Its last day (YYYY-MM-DD); null = until removed. */
  expiresOn: string | null
  removedAt: string | null
  readCount: number
}

/** A post on the bảng tin, as a student sees it. */
export interface Announcement {
  id: number
  category: AnnouncementCategory
  title: string
  body: string
  pinned: boolean
  read: boolean
  createdAt: string
}

/** A notification sent to this student only. */
export interface AppNotification {
  id: number
  title: string
  body: string
  read: boolean
  createdAt: string
}

// ---- Đợt 2, nhận phòng muộn ----

/** A booking's late check-in: whether one may be asked for, the allowed days, and the request if any. */
export interface LateCheckIn {
  canRequest: boolean
  earliest: string | null
  latest: string | null
  status: LateCheckInStatus | null
  requestedOn: string | null
  approvedOn: string | null
  decisionNote: string | null
}

export type LateCheckInStatus = 'PENDING' | 'APPROVED' | 'REJECTED'

/** GET /admin/late-checkins; booking, room and limits may be null once decided. */
export interface LateCheckInRequest {
  id: number
  bookingId: number | null
  studentCode: string
  fullName: string
  room: string | null
  bedLabel: string | null
  termName: string
  reason: string
  requestedOn: string
  deadline: string | null
  latest: string | null
  status: LateCheckInStatus
  approvedOn: string | null
  decisionNote: string | null
  createdByStudent: boolean
  createdAt: string
  decidedAt: string | null
}

// ---- Quyền riêng tư ----

export interface ErasureInfo {
  id: number
  status: 'PENDING' | 'REJECTED'
  reason: string | null
  requestedAt: string
  decidedAt: string | null
  note: string | null
}

/** GET /me/privacy. `blockers`: why a request to erase would be refused now. */
export interface PrivacyStatus {
  noticeVersion: string
  readVersion: string | null
  readAt: string | null
  erasure: ErasureInfo | null
  blockers: string[]
}

export interface ErasureRequest {
  id: number
  studentId: number
  studentCode: string
  fullName: string
  reason: string | null
  status: 'PENDING' | 'REJECTED' | 'COMPLETED'
  requestedAt: string
  decidedAt: string | null
  decidedBy: string | null
  note: string | null
  blockers: string[]
}

// ---- Ngày gia đình ----

export type GuestStatus = 'NOT_ARRIVED' | 'INSIDE' | 'OVERDUE' | 'LEFT' | 'NO_SHOW'

/** Name, relationship and birth year are null once purged (90 days after the day, or the student erased). */
export interface FamilyGuest {
  id: number
  fullName: string | null
  relationship: string | null
  birthYear: number | null
  status: GuestStatus
}

export interface StudentFamilyDay {
  id: number
  title: string
  area: string
  note: string | null
  heldOn: string
  buildingCodes: string[]
  registrationClosesAt: string
  maxGuests: number
  cancelReason: string | null
  canRegister: boolean
  slots: { id: number; startsAt: string; endsAt: string; remaining: number }[]
  registration: { slotId: number; startsAt: string; endsAt: string; canCancel: boolean; guests: FamilyGuest[] } | null
}

export interface FamilyDaySlot {
  id: number
  startsAt: string
  endsAt: string
  capacity: number
  registered: number
  arrived: number
  /** Includes overdue. */
  inside: number
  overdue: number
  noShow: number
}

export interface FamilyDay {
  id: number
  title: string
  area: string
  note: string | null
  heldOn: string
  buildingCodes: string[]
  registrationClosesAt: string
  maxGuests: number
  /** UPCOMING includes a day in progress. */
  status: 'UPCOMING' | 'ENDED' | 'CANCELLED'
  cancelReason: string | null
  createdBy: string
  createdAt: string
  canCancel: boolean
  slots: FamilyDaySlot[]
}

export interface DeskGuest extends FamilyGuest {
  studentCode: string
  studentName: string
  room: string | null
  slotId: number
  startsAt: string
  endsAt: string
  checkedInAt: string | null
  checkedOutAt: string | null
  canCheckIn: boolean
}

// ---- Nhân viên theo khu, lịch trực (spec 2026-12-23-nhan-vien-theo-khu) ----

/** weekday 1 = Thứ Hai … 7 = Chủ nhật; a shift ending at or before its start runs into the next day. */
export interface Shift {
  weekday: number
  startsAt: string
  endsAt: string
}

export interface BuildingRef {
  id: number
  code: string
}

export interface StaffPerson {
  id: number
  fullName: string | null
  email: string
  onDuty: boolean
  heldTickets: number
  buildings: BuildingRef[]
  /** This week has its own shifts instead of the template. */
  custom: boolean
  shifts: Shift[]
  template: Shift[]
}

export interface StaffingBoard {
  week: string
  editable: boolean
  people: StaffPerson[]
  gaps: { buildingId: number; buildingCode: string; kind: 'NO_STAFF' | 'NO_SHIFT' }[]
}

/** Dự báo kỳ tới (đặc tả 23/12/2026). Every rate is a percent, 0–100; null means "not known", never 0. */
export interface ForecastRule {
  kind: 'SAME_SEASON' | 'AVERAGE' | 'TOTAL_ONLY'
  terms: string[]
}
export type ForecastPhase = 'BEFORE' | 'OPEN' | 'CLOSED'
export interface ForecastRoom {
  roomTypeId: number
  roomTypeName: string
  gender: Gender
  beds: number
  residents: number
  shortBy: number
  paid: number
  price: number | null
}
export interface ForecastHistory {
  name: string
  manual: boolean
  source: string | null
  bedsKnown: boolean
  beds: number
  residents: number
  renewals: number | null
  rate: number | null
  renewalRate: number | null
  latePercent: number | null
}
export interface Forecast {
  term: { id: number; name: string; startDate: string } | null
  termsUsed: number
  confidence: 'LOW' | 'MEDIUM' | null
  residents: number | null
  beds: number | null
  rate: number | null
  rateLow: number | null
  rateHigh: number | null
  renewalRate: number | null
  renewals: number | null
  fresh: number | null
  latePercent: number | null
  roomFee: number | null
  missingPrices: string[]
  renewalPhase: ForecastPhase | null
  newPhase: ForecastPhase | null
  renewalRule: ForecastRule | null
  freshRule: ForecastRule | null
  rooms: ForecastRoom[]
  /** Oldest first. */
  history: ForecastHistory[]
  checks: { term: string; predicted: number; actual: number; diff: number }[]
  averageError: number | null
}
export interface ForecastCommentView {
  comment: { tomTat: string; dangChuY: string[]; nenChuanBi: string[] } | null
}
export interface PastTermRoom {
  roomTypeId: number
  roomTypeName: string
  gender: Gender
  beds: number
  residents: number
  renewals: number | null
}
export interface PastTermView {
  id: number
  season: Season
  year: number
  name: string
  latePercent: number | null
  source: string
  rooms: PastTermRoom[]
}
