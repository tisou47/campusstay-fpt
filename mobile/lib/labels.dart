/// Vietnamese names of every status the backend sends (test/labels_test.dart reads them from the Java sources).
library;

const applicationStatus = {
  'PENDING_PAYMENT': 'Đang giữ chỗ, chờ thanh toán',
  'PAID_WAITING_ALLOCATION': 'Đã thanh toán, chờ xếp phòng',
  'ALLOCATED': 'Đã có giường',
  'LATE_PAYMENT_HOLD': 'Trả muộn, chờ xử lý',
  'EXPIRED': 'Hết hạn giữ chỗ',
  'CANCELLED': 'Đã hủy',
};

const applicationType = {'RENEWAL': 'Gia hạn', 'NEW': 'Đăng ký mới'};

const invoiceStatus = {
  'UNPAID': 'Chưa thanh toán',
  'PARTIALLY_PAID': 'Đã trả một phần',
  'PAID': 'Đã thanh toán',
  'CANCELLED': 'Đã hủy',
};

const transactionResult = {
  'MATCHED': 'Khớp',
  'UNDERPAID': 'Trả thiếu',
  'OVERPAID': 'Trả thừa',
  'LATE': 'Trả trễ',
  'UNMATCHED': 'Không khớp',
};

const terminationReason = {'DISCIPLINE': 'Kỷ luật', 'SCHOOL': 'Từ phía nhà trường'};

const bookingStatus = {
  'ASSIGNED': 'Đã xếp, chưa nhận phòng',
  'CHECKED_IN': 'Đang ở',
  'OVERSTAY': 'Quá hạn trả phòng',
  'CHECKOUT_PENDING': 'Chờ kiểm tra trả phòng',
  'CHECKOUT_REVIEW': 'Chờ sinh viên xác nhận',
  'CHECKED_OUT': 'Đã trả phòng',
  'TRANSFERRED': 'Đã đổi phòng',
  'CANCELLED': 'Đã hủy',
  'NO_SHOW': 'Không đến',
};

/// What an item of an inspection record is like.
const condition = {'OK': 'Tốt', 'DAMAGED': 'Hỏng', 'MISSING': 'Mất'};

const recordKind = {'CHECK_IN': 'Biên bản nhận phòng', 'CHECK_OUT': 'Biên bản trả phòng'};

const itemScope = {'PERSONAL': 'Cá nhân', 'SHARED': 'Dùng chung'};

const academicStatus = {'ACTIVE': 'Đang học', 'RESERVED': 'Bảo lưu', 'DROPPED': 'Thôi học'};

const gender = {'MALE': 'Nam', 'FEMALE': 'Nữ'};

/// A value newer than this app asks for an update instead of showing a raw code.
String labelOf(Map<String, String> labels, String value) => labels[value] ?? 'Trạng thái khác, hãy cập nhật ứng dụng';

/// A cancelled invoice that still took money is being refunded.
String invoiceStatusLabel(String status, num paidAmount) =>
    status == 'CANCELLED' && paidAmount > 0 ? 'Đã hủy — hoàn tiền' : labelOf(invoiceStatus, status);

/// Đơn đổi phòng (spec 2026-12-22-doi-phong).
const roomChangeKind = {'MOVE': 'Chuyển phòng', 'SWAP': 'Hoán đổi'};

const roomChangeStatus = {
  'INVITED': 'Chờ người được mời đồng ý',
  'PENDING': 'Chờ duyệt',
  'APPROVED': 'Đã đổi',
  'REJECTED': 'Bị từ chối',
  'DECLINED': 'Lời mời bị từ chối',
  'EXPIRED': 'Hết hạn',
  'CANCELLED': 'Đã hủy',
};

/// Phiếu sửa chữa (spec 2026-12-22-bao-tri).
const maintenanceCategory = {
  'ELECTRICAL': 'Điện',
  'PLUMBING': 'Nước / vệ sinh',
  'FURNITURE': 'Nội thất',
  'OTHER': 'Khác',
};

const maintenanceUrgency = {'NORMAL': 'Thường', 'URGENT': 'Khẩn'};

const maintenanceStatus = {
  'OPEN': 'Mới',
  'IN_PROGRESS': 'Đang xử lý',
  'RESOLVED': 'Chờ xác nhận',
  'CLOSED': 'Hoàn tất',
  'CANCELLED': 'Đã hủy',
};

const maintenanceEvent = {
  'CREATED': 'Tạo phiếu',
  'TAKEN': 'Cán bộ nhận việc',
  'ASSIGNED': 'Giao việc',
  'NOTE': 'Ghi chú',
  'RESOLVED': 'Cán bộ báo đã sửa xong',
  'CONFIRMED': 'Sinh viên xác nhận đã sửa',
  'REOPENED': 'Báo chưa sửa xong',
  'CANCELLED': 'Hủy phiếu',
  'AUTO_CLOSED': 'Tự đóng vì quá hạn xác nhận',
  'DAMAGE_CONFIRMED': 'Cán bộ xác nhận hỏng',
  'NOT_DAMAGED': 'Cán bộ kiểm tra thấy không hỏng',
};

/// Bảng tin (spec 2026-12-22-bang-tin), same words as the web.
const announcementCategory = {
  'REGISTRATION': 'Đăng ký',
  'FINANCE': 'Tài chính',
  'RULES': 'Nội quy',
  'OPERATIONS': 'Vận hành',
};
