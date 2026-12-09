-- Lát 6: bản xem trước / kết quả xếp phòng.

-- room_type_id, gender: bộ lọc lúc chạy (null = tất cả). options: {"splitOversizedGroups": bool}.
-- snapshot_hash: SHA-256 của đầu vào lúc xem trước; xác nhận tính lại, khác thì bản thành STALE.
-- result: mỗi cụm (loại phòng × giới tính) gồm danh sách xếp, ngoại lệ, báo cáo, giải thích.
CREATE TABLE allocation_batches (
    id            BIGSERIAL PRIMARY KEY,
    term_id       BIGINT      NOT NULL REFERENCES academic_terms (id),
    room_type_id  BIGINT REFERENCES room_types (id),
    gender        VARCHAR(10) CHECK (gender IN ('MALE', 'FEMALE')),
    options       JSONB       NOT NULL,
    status        VARCHAR(10) NOT NULL CHECK (status IN ('PREVIEW', 'COMMITTED', 'DISCARDED', 'STALE')),
    snapshot_hash VARCHAR(64) NOT NULL,
    result        JSONB       NOT NULL,
    created_by    BIGINT REFERENCES users (id),
    created_at    TIMESTAMPTZ NOT NULL,
    committed_by  BIGINT REFERENCES users (id),
    committed_at  TIMESTAMPTZ
);
CREATE INDEX ix_allocation_batches_term ON allocation_batches (term_id, status);
