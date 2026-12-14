-- Lát 26 dòng 65: đơn trả trễ hết suất (LATE_PAYMENT_HOLD) đã được hoàn toàn bộ, không còn là đơn đang có trong kỳ,
-- nên không chặn sinh viên đăng ký lại.
DROP INDEX ux_applications_student_term;
CREATE UNIQUE INDEX ux_applications_student_term ON room_applications (student_id, term_id)
    WHERE status IN ('PENDING_PAYMENT', 'PAID_WAITING_ALLOCATION', 'ALLOCATED');
