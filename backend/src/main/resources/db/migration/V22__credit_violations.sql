-- Lát 25: điểm uy tín. Điểm không lưu: CREDIT_START trừ tổng điểm trừ của các vi phạm chưa hủy.
-- ON DELETE CASCADE chỉ có tác dụng khi xóa thẳng bằng SQL: StudentUsage chặn xóa sinh viên có vi phạm.
CREATE TABLE credit_violations
(
    id            BIGSERIAL PRIMARY KEY,
    student_id    BIGINT       NOT NULL REFERENCES students (id) ON DELETE CASCADE,
    occurred_on   DATE         NOT NULL,
    content       VARCHAR(500) NOT NULL CHECK (char_length(content) BETWEEN 10 AND 500),
    points        INT          NOT NULL CHECK (points BETWEEN 1 AND 100),
    recorded_by   BIGINT       NOT NULL REFERENCES users (id),
    recorded_at   TIMESTAMPTZ  NOT NULL,
    cancelled_by  BIGINT REFERENCES users (id),
    cancelled_at  TIMESTAMPTZ,
    cancel_reason VARCHAR(500),
    CHECK ((cancelled_at IS NULL) = (cancelled_by IS NULL) AND (cancelled_at IS NULL) = (cancel_reason IS NULL))
);

CREATE INDEX idx_credit_violations_student ON credit_violations (student_id);
