-- Quyền riêng tư (docs/superpowers/specs/2026-12-23-quyen-rieng-tu-design.md §6.1).

-- Lúc hồ sơ bị ẩn danh theo yêu cầu; có giá trị thì không gì được ghi lại vào hồ sơ này.
ALTER TABLE students ADD COLUMN erased_at TIMESTAMPTZ;

CREATE TABLE privacy_notice_reads (
    student_id BIGINT      NOT NULL REFERENCES students (id) ON DELETE CASCADE,
    version    VARCHAR(20) NOT NULL,
    read_at    TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (student_id, version)
);

CREATE TABLE erasure_requests (
    id           BIGSERIAL PRIMARY KEY,
    student_id   BIGINT      NOT NULL REFERENCES students (id),
    reason       VARCHAR(500),
    status       VARCHAR(9)  NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'REJECTED', 'COMPLETED')),
    requested_at TIMESTAMPTZ NOT NULL,
    decided_by   BIGINT REFERENCES users (id),
    decided_at   TIMESTAMPTZ,
    note         VARCHAR(500),
    CHECK ((status = 'PENDING') = (decided_at IS NULL)),
    CHECK (status <> 'REJECTED' OR note IS NOT NULL)
);
CREATE INDEX ix_erasure_requests_student ON erasure_requests (student_id);
CREATE UNIQUE INDEX ux_erasure_requests_pending ON erasure_requests (student_id) WHERE status = 'PENDING';
