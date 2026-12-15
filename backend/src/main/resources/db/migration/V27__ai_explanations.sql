-- Lát 32: lời giải thích ghép phòng do AI viết, lưu theo nội dung đã gửi nên bản xem trước nào cũng dùng lại được.
-- Không có id sinh viên. deploy/demo-reset.sh giữ bảng này qua lần đặt lại demo.
CREATE TABLE ai_explanations (
    hash          CHAR(64)     PRIMARY KEY, -- SHA-256 của model, câu lệnh và nội dung gửi đi
    model         VARCHAR(100) NOT NULL,
    result        JSONB        NOT NULL,
    input_tokens  BIGINT       NOT NULL,
    output_tokens BIGINT       NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);
