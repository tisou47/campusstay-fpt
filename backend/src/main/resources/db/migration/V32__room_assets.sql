-- Sổ tài sản từng phòng (spec 2026-12-22-tai-san-phong §5.1).

-- Bộ món chuẩn của loại phòng.
CREATE TABLE room_type_items (
    room_type_id BIGINT NOT NULL REFERENCES room_types (id) ON DELETE CASCADE,
    item_id      BIGINT NOT NULL REFERENCES inspection_items (id) ON DELETE CASCADE,
    PRIMARY KEY (room_type_id, item_id)
);

-- Mỗi món một dòng. bed_space_id null = đồ chung của phòng. Bỏ món thì giữ dòng lại để còn lịch sử.
CREATE TABLE room_assets (
    id           BIGSERIAL PRIMARY KEY,
    room_id      BIGINT      NOT NULL REFERENCES rooms (id) ON DELETE CASCADE,
    bed_space_id BIGINT REFERENCES bed_spaces (id) ON DELETE CASCADE,
    item_id      BIGINT      NOT NULL REFERENCES inspection_items (id),
    condition    VARCHAR(10) NOT NULL DEFAULT 'OK' CHECK (condition IN ('OK', 'DAMAGED', 'MISSING')),
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    removed_at   TIMESTAMPTZ
);
CREATE UNIQUE INDEX ux_room_assets_bed ON room_assets (bed_space_id, item_id) WHERE removed_at IS NULL AND bed_space_id IS NOT NULL;
CREATE UNIQUE INDEX ux_room_assets_room ON room_assets (room_id, item_id) WHERE removed_at IS NULL AND bed_space_id IS NULL;
CREATE INDEX ix_room_assets_room ON room_assets (room_id);
CREATE INDEX ix_room_assets_item ON room_assets (item_id);

CREATE TABLE room_asset_events (
    id             BIGSERIAL PRIMARY KEY,
    asset_id       BIGINT      NOT NULL REFERENCES room_assets (id) ON DELETE CASCADE,
    at             TIMESTAMPTZ NOT NULL,
    actor_id       BIGINT REFERENCES users (id),
    kind           VARCHAR(10) NOT NULL CHECK (kind IN ('ADDED', 'CONDITION', 'REMOVED')),
    from_condition VARCHAR(10),
    to_condition   VARCHAR(10),
    source         VARCHAR(12) NOT NULL CHECK (source IN ('MANUAL', 'INSPECTION', 'MAINTENANCE')),
    source_id      BIGINT,
    note           VARCHAR(500)
);
CREATE INDEX ix_room_asset_events_asset ON room_asset_events (asset_id, id);

ALTER TABLE maintenance_requests ADD COLUMN asset_id BIGINT REFERENCES room_assets (id) ON DELETE SET NULL;
CREATE INDEX ix_maintenance_requests_asset ON maintenance_requests (asset_id) WHERE asset_id IS NOT NULL;

-- Dữ liệu đang có: mọi mục đang bật, trừ "Điều hòa" ở loại phòng không có điều hòa.
INSERT INTO room_type_items (room_type_id, item_id)
SELECT t.id, i.id FROM room_types t CROSS JOIN inspection_items i
WHERE i.active AND (i.code <> 'AIR_CON' OR t.has_air_conditioner);

INSERT INTO room_assets (room_id, bed_space_id, item_id)
SELECT r.id, bs.id, i.id
FROM rooms r JOIN room_type_items ti ON ti.room_type_id = r.room_type_id JOIN inspection_items i ON i.id = ti.item_id
LEFT JOIN bed_spaces bs ON bs.room_id = r.id AND i.scope = 'PERSONAL'
WHERE i.scope = 'SHARED' OR bs.id IS NOT NULL
ORDER BY r.id, bs.id NULLS LAST, i.sort_order;

INSERT INTO room_asset_events (asset_id, at, kind, to_condition, source, note)
SELECT id, now(), 'ADDED', 'OK', 'MANUAL', 'Lập sổ ban đầu' FROM room_assets;
