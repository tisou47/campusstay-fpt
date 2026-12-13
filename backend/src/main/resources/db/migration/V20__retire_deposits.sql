-- Lát 23 (BR-TT-03, đặc tả mục 2 "Cọc đã thu"): KTX bỏ thu cọc. Cọc đang giữ thành khoản Cần hoàn; hóa đơn đăng ký
-- chưa trả đủ bỏ dòng cọc. Bảng deposits giữ lại làm lịch sử. Mỗi thay đổi ghi một dòng nhật ký (người làm: hệ thống),
-- nối vào chuỗi băm như AuditService (V16).

-- Sinh viên có cọc mà chưa có đơn ở nào (đã trả, chờ xếp phòng).
ALTER TABLE refunds ALTER COLUMN booking_id DROP NOT NULL;

DO $$
DECLARE
    d       RECORD;
    inv     RECORD;
    v_booking BIGINT;
    v_refund  BIGINT;
    v_line    NUMERIC;
    v_amount  NUMERIC;
    v_excess  NUMERIC;
    v_tx      BIGINT;
    v_status  TEXT;
    v_id      BIGINT;
    v_at      TIMESTAMPTZ;
    v_prev    TEXT;
    v_before  JSONB;
    v_after   JSONB;
    -- Giờ nghiệp vụ: trên máy demo cộng độ lệch đồng hồ demo (0 ở môi trường thật).
    v_now     TIMESTAMPTZ := now() + make_interval(secs => coalesce((SELECT offset_seconds FROM demo_clock WHERE id = 1), 0));
BEGIN
    PERFORM pg_advisory_xact_lock(15000001); -- AuditService.CHAIN_LOCK_KEY

    -- 1, 2: mỗi cọc HELD thành một khoản Cần hoàn nguyên số, gắn đơn ở mới nhất (hoặc rỗng), rồi SETTLED. Không trừ nợ.
    FOR d IN SELECT id, student_id, amount FROM deposits WHERE status = 'HELD' ORDER BY id LOOP
        SELECT b.id INTO v_booking FROM bookings b JOIN academic_terms t ON t.id = b.term_id
        WHERE b.student_id = d.student_id ORDER BY t.start_date DESC, b.id DESC LIMIT 1;
        INSERT INTO refunds (student_id, booking_id, kind, amount, reason, created_at)
        VALUES (d.student_id, v_booking, 'DEPOSIT', d.amount, 'Hoàn cọc: KTX bỏ thu cọc', v_now)
        RETURNING id INTO v_refund;
        UPDATE deposits SET status = 'SETTLED', settled_at = v_now WHERE id = d.id;

        v_id := nextval(pg_get_serial_sequence('audit_log', 'id'));
        v_at := clock_timestamp();
        v_prev := coalesce((SELECT hash::text FROM audit_log ORDER BY id DESC LIMIT 1), repeat('0', 64));
        v_before := jsonb_build_object('depositId', d.id, 'status', 'HELD', 'amount', d.amount);
        v_after := jsonb_build_object('depositId', d.id, 'status', 'SETTLED', 'refundId', v_refund, 'bookingId', v_booking);
        INSERT INTO audit_log (id, occurred_at, actor_id, actor_roles, action, target_type, target_id, before_state,
                               after_state, reason, prev_hash, hash)
        VALUES (v_id, v_at, NULL, NULL, 'DEPOSIT_RETIRE', 'STUDENT', d.student_id::text, v_before, v_after,
                'KTX bỏ thu cọc (lát 23)', v_prev,
                audit_log_hash(v_id, v_at, NULL, NULL, 'DEPOSIT_RETIRE', 'STUDENT', d.student_id::text, v_before, v_after,
                               'KTX bỏ thu cọc (lát 23)', v_prev));
    END LOOP;

    -- 3: hóa đơn chưa trả đủ có dòng cọc: bỏ dòng, giảm số tiền; trả nhiều hơn số mới thì PAID, phần thừa vào
    -- refund_due của giao dịch mới nhất (luồng trả thừa, BR-TT-06).
    FOR inv IN SELECT i.id, i.amount, i.paid_amount, i.status, i.application_id FROM invoices i
               WHERE i.status IN ('UNPAID', 'PARTIALLY_PAID')
                 AND EXISTS (SELECT 1 FROM invoice_lines l WHERE l.invoice_id = i.id AND l.line_type = 'DEPOSIT')
               ORDER BY i.id LOOP
        SELECT sum(amount) INTO v_line FROM invoice_lines WHERE invoice_id = inv.id AND line_type = 'DEPOSIT';
        DELETE FROM invoice_lines WHERE invoice_id = inv.id AND line_type = 'DEPOSIT';
        v_amount := inv.amount - v_line;
        v_excess := greatest(inv.paid_amount - v_amount, 0);
        v_status := CASE WHEN inv.paid_amount >= v_amount THEN 'PAID' ELSE inv.status END;
        UPDATE invoices SET amount = v_amount, status = v_status,
                            paid_at = CASE WHEN v_status = 'PAID' THEN coalesce(paid_at, v_now) ELSE paid_at END
        WHERE id = inv.id;
        IF v_excess > 0 THEN
            SELECT id INTO v_tx FROM payment_transactions WHERE invoice_id = inv.id ORDER BY received_at DESC, id DESC LIMIT 1;
            UPDATE payment_transactions SET refund_due = refund_due + v_excess WHERE id = v_tx;
        END IF;
        -- Đơn đăng ký còn chờ thanh toán mà hóa đơn nay đã PAID: tác vụ HOLD_EXPIRY xử lý như một lần trả đủ
        -- (RegistrationService.markPaid hoặc settleLate), để đơn gia hạn và đơn quá hạn giữ chỗ đi đúng luồng.

        v_id := nextval(pg_get_serial_sequence('audit_log', 'id'));
        v_at := clock_timestamp();
        v_prev := coalesce((SELECT hash::text FROM audit_log ORDER BY id DESC LIMIT 1), repeat('0', 64));
        v_before := jsonb_build_object('amount', inv.amount, 'paidAmount', inv.paid_amount, 'status', inv.status);
        v_after := jsonb_build_object('amount', v_amount, 'paidAmount', inv.paid_amount, 'status', v_status,
                                      'refundDue', v_excess);
        INSERT INTO audit_log (id, occurred_at, actor_id, actor_roles, action, target_type, target_id, before_state,
                               after_state, reason, prev_hash, hash)
        VALUES (v_id, v_at, NULL, NULL, 'INVOICE_DEPOSIT_REMOVE', 'INVOICE', inv.id::text, v_before, v_after,
                'KTX bỏ thu cọc (lát 23)', v_prev,
                audit_log_hash(v_id, v_at, NULL, NULL, 'INVOICE_DEPOSIT_REMOVE', 'INVOICE', inv.id::text, v_before,
                               v_after, 'KTX bỏ thu cọc (lát 23)', v_prev));
    END LOOP;
END $$;
