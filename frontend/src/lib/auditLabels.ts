import type { AuditCheck } from '../api/types'

/** One label per action the backend logs (auditLabels.test.ts reads the Java sources to make sure). */
export const AUDIT_ACTION_LABELS: Record<string, string> = {
  DOOR_CODE_VIEW: 'Xem mã cửa',
  DOOR_CODE_SET: 'Đổi mã cửa',
  INSPECTION_SUBMIT: 'Sinh viên nộp biên bản',
  INSPECTION_AUTO: 'Tự chốt biên bản nhận phòng',
  PHOTO_STORE: 'Tải ảnh lên',
  SELF_CHECKOUT: 'Sinh viên tự trả phòng',
  STAFF_CHECKIN: 'Nhân viên nhận phòng tại quầy',
  ROLLOVER_EARLY: 'Trả đơn kỳ cũ khi nhận sớm đúng giường',
  STAFF_CHECKOUT: 'Nhân viên trả phòng hộ',
  STAFF_CHECKOUT_OVERSTAY: 'Trả phòng hộ đơn quá hạn',
  ROOM_TRANSFER: 'Đổi phòng',
  ROOM_SWAP: 'Hoán đổi giường',
  ROOM_CHANGE_SENT: 'Gửi đơn đổi phòng',
  ROOM_CHANGE_ACCEPTED: 'Đồng ý hoán đổi giường',
  ROOM_CHANGE_DECLINED: 'Từ chối lời mời hoán đổi',
  ROOM_CHANGE_CANCELLED: 'Hủy đơn đổi phòng',
  ROOM_CHANGE_EXPIRED: 'Lời mời hoán đổi hết hạn',
  ROOM_CHANGE_APPROVED: 'Duyệt đơn đổi phòng',
  ROOM_CHANGE_REJECTED: 'Từ chối đơn đổi phòng',
  ANNOUNCEMENT_CREATE: 'Đăng tin',
  ANNOUNCEMENT_PIN: 'Ghim tin',
  ANNOUNCEMENT_UNPIN: 'Bỏ ghim tin',
  ANNOUNCEMENT_REMOVE: 'Gỡ tin',
  CHECKOUT_REVIEW_CONFIRM: 'Xác nhận kiểm tra phòng',
  DAMAGE_CHARGE_CREATE: 'Lập khoản bồi thường',
  DAMAGE_SPLIT_EDIT: 'Sửa cách chia bồi thường',
  DISPUTE: 'Khiếu nại',
  DISPUTE_DECISION: 'Quyết định khiếu nại',
  OVERSTAY_MARK: 'Đánh dấu quá hạn trả phòng',
  SETTLEMENT: 'Quyết toán trả phòng',
  REFUND_MARKED: 'Đánh dấu đã hoàn tiền',
  REFUND_BOUNCED: 'Ngân hàng trả lại khoản hoàn',
  TRANSACTION_REFUND_MARKED: 'Đánh dấu đã hoàn tiền chuyển thừa',
  DEPOSIT_RETIRE: 'Chuyển cọc đã thu thành khoản cần hoàn',
  INVOICE_DEPOSIT_REMOVE: 'Bỏ dòng cọc khỏi hóa đơn',
  TRANSACTION_MATCH: 'Ghép tay giao dịch',
  REFUND_ACCOUNT_UPDATE: 'Sửa số tài khoản nhận hoàn',
  SETTING_UPDATE: 'Sửa cấu hình',
  TERM_PRICE_UPDATE: 'Sửa giá phòng của kỳ',
  INVOICE_WRITE_OFF: 'Xóa nợ hóa đơn',
  CREDIT_VIOLATION_RECORD: 'Ghi vi phạm nội quy',
  CREDIT_VIOLATION_CANCEL: 'Hủy vi phạm nội quy',
  INSPECTION_ITEM_CREATE: 'Thêm mục tài sản',
  INSPECTION_ITEM_UPDATE: 'Sửa mục tài sản',
  INSPECTION_ITEM_DELETE: 'Xóa mục tài sản',
  PASSWORD_CHANGE: 'Đổi mật khẩu',
  LOGOUT_ALL: 'Đăng xuất mọi máy',
  ACCOUNT_CREATE: 'Tạo tài khoản',
  ACCOUNT_UPDATE: 'Sửa tài khoản',
  ACCOUNT_LOCK: 'Khóa tài khoản',
  ACCOUNT_UNLOCK: 'Mở khóa tài khoản',
  ACCOUNT_RESET_PASSWORD: 'Đặt lại mật khẩu',
  MAINTENANCE_CREATED: 'Tạo phiếu sửa chữa',
  MAINTENANCE_TAKEN: 'Nhận phiếu sửa chữa',
  MAINTENANCE_ASSIGNED: 'Giao phiếu sửa chữa',
  MAINTENANCE_RESOLVED: 'Đánh dấu đã sửa xong',
  MAINTENANCE_REOPENED: 'Sinh viên báo chưa sửa xong',
  MAINTENANCE_CLOSED: 'Đóng phiếu sửa chữa',
  MAINTENANCE_CANCELLED: 'Hủy phiếu sửa chữa',
}

export const AUDIT_TARGET_LABELS: Record<string, string> = {
  BOOKING: 'Đơn ở',
  ROOM: 'Phòng',
  REFUND: 'Khoản hoàn',
  SETTING: 'Cấu hình',
  STUDENT: 'Sinh viên',
  INSPECTION: 'Biên bản',
  PHOTO: 'Ảnh',
  TRANSACTION: 'Giao dịch',
  INVOICE: 'Hóa đơn',
  INSPECTION_ITEM: 'Mục tài sản',
  TERM: 'Kỳ học',
  ACCOUNT: 'Tài khoản',
  MAINTENANCE: 'Phiếu sửa chữa',
  ROOM_CHANGE: 'Đơn đổi phòng',
  ANNOUNCEMENT: 'Bảng tin',
}

export const ROLE_LABELS: Record<string, string> = {
  STUDENT: 'Sinh viên',
  DORM_STAFF: 'Nhân viên KTX',
  DORM_MANAGER: 'Quản lý KTX',
  ACCOUNTANT: 'Kế toán',
  SUPER_ADMIN: 'Quản trị hệ thống',
}

/** "Đạt: 120 dòng, 14 ảnh", or what is wrong and at which row. */
export function checkSummary(c: AuditCheck): string {
  if (c.passed) return `Đạt: ${c.rowCount} dòng, ${c.photoCount} ảnh`
  const chain = {
    CONTENT: `nội dung bị sửa ở dòng ${c.brokenId}`,
    LINK: `có dòng bị xóa, chèn hoặc sửa ngay trước dòng ${c.brokenId}`,
    TAIL: `dòng ${c.brokenId} đã mất hoặc bị đổi`,
    PHOTO: '',
  }[c.errorKind!]
  const photos = c.badPhotos.length ? `${c.badPhotos.length} ảnh bị sửa hoặc mất` : ''
  return 'Không đạt: ' + [chain, photos].filter(Boolean).join('; ')
}
