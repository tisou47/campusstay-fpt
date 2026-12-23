-- Người giữ phiếu tới xem: xác nhận hỏng, hoặc thấy không hỏng (BR-TS-05).
ALTER TABLE maintenance_request_events DROP CONSTRAINT maintenance_request_events_kind_check;
ALTER TABLE maintenance_request_events ADD CONSTRAINT maintenance_request_events_kind_check
    CHECK (kind IN ('CREATED', 'TAKEN', 'ASSIGNED', 'NOTE', 'RESOLVED', 'CONFIRMED', 'REOPENED', 'CANCELLED', 'AUTO_CLOSED',
                    'AUTO_ASSIGNED', 'RELEASED', 'DAMAGE_CONFIRMED', 'NOT_DAMAGED'));
