package vn.edu.fpt.campusstay.operations;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.common.BusinessException;

import java.math.BigDecimal;
import java.util.List;

/** The inspection catalog (spec slice 7 §3.1). Records copy name and price, so edits never touch old records. */
@Service
public class InspectionItemService {

    public record ItemView(long id, String code, String name, int sortOrder, boolean active, BigDecimal damagePrice,
                           String scope, String category) {}

    private static final String SELECT = "SELECT id, code, name, sort_order, active, damage_price, scope, category FROM inspection_items";

    private final JdbcClient jdbc;
    private final AuditService audit;

    public InspectionItemService(JdbcClient jdbc, AuditService audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<ItemView> list() {
        return jdbc.sql(SELECT + " ORDER BY sort_order, id").query(ItemView.class).list();
    }

    /** Active items, in display order: every one must be ticked on a record. */
    public List<ItemView> active() {
        return jdbc.sql(SELECT + " WHERE active ORDER BY sort_order, id").query(ItemView.class).list();
    }

    @Transactional
    public ItemView create(InspectionItemController.ItemRequest r) {
        try {
            long id = jdbc.sql("""
                            INSERT INTO inspection_items (code, name, sort_order, active, damage_price, scope, category)
                            VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING id""")
                    .params(r.code(), r.name().trim(), r.sortOrder(), r.active() == null || r.active(), r.damagePrice(), r.scope(),
                            r.category().trim())
                    .query(Long.class).single();
            ItemView created = get(id);
            audit.record("INSPECTION_ITEM_CREATE", AuditTarget.inspectionItem(id), null, created, null);
            return created;
        } catch (DuplicateKeyException e) {
            throw duplicate(r.code());
        }
    }

    @Transactional
    public ItemView update(long id, InspectionItemController.ItemRequest r) {
        ItemView before = lock(id);
        if (!before.code().equals(r.code()) && used(before.code())) {
            throw new BusinessException(HttpStatus.CONFLICT, "CODE_IN_USE", "Mục này đã có trong biên bản nên không đổi mã được");
        }
        if (!before.scope().equals(r.scope()) && inRegister(id, " AND removed_at IS NULL")) {
            throw new BusinessException(HttpStatus.CONFLICT, "IN_USE",
                    "Mục này đang có trong sổ tài sản của phòng nên không đổi đồ riêng, đồ chung được");
        }
        try {
            jdbc.sql("""
                            UPDATE inspection_items SET code = ?, name = ?, sort_order = ?, active = ?, damage_price = ?, scope = ?,
                                category = ? WHERE id = ?""")
                    .params(r.code(), r.name().trim(), r.sortOrder(), r.active() == null || r.active(), r.damagePrice(), r.scope(),
                            r.category().trim(), id)
                    .update();
        } catch (DuplicateKeyException e) {
            throw duplicate(r.code());
        }
        ItemView after = get(id);
        audit.record("INSPECTION_ITEM_UPDATE", AuditTarget.inspectionItem(id), before, after, null);
        return after;
    }

    @Transactional
    public void delete(long id) {
        ItemView item = lock(id);
        if (used(item.code())) {
            throw new BusinessException(HttpStatus.CONFLICT, "IN_USE",
                    "Mục này đã có trong biên bản nên không xóa được; hãy chuyển sang vô hiệu hóa");
        }
        if (inRegister(id, "")) {
            throw new BusinessException(HttpStatus.CONFLICT, "IN_USE",
                    "Mục này đã có trong sổ tài sản của phòng nên không xóa được; hãy chuyển sang vô hiệu hóa");
        }
        jdbc.sql("DELETE FROM inspection_items WHERE id = ?").param(id).update();
        audit.record("INSPECTION_ITEM_DELETE", AuditTarget.inspectionItem(id), item, null, null);
    }

    /** Some record already holds this code: renaming or deleting it would orphan the record's lines (lát 26 dòng 40). */
    private boolean used(String code) {
        return jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM inspection_records r, jsonb_array_elements(r.items) e
                                       WHERE e->>'code' = ?)""")
                .param(code).query(Boolean.class).single();
    }

    private boolean inRegister(long id, String only) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM room_assets WHERE item_id = ?" + only + ")").param(id).query(Boolean.class).single();
    }

    /** Locked, so the "before" in the audit log is what this change really replaced. */
    private ItemView lock(long id) {
        return jdbc.sql(SELECT + " WHERE id = ? FOR UPDATE").param(id).query(ItemView.class).optional()
                .orElseThrow(BusinessException::notFound);
    }

    ItemView get(long id) {
        return jdbc.sql(SELECT + " WHERE id = ?").param(id).query(ItemView.class).optional()
                .orElseThrow(BusinessException::notFound);
    }

    private static BusinessException duplicate(String code) {
        return new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_CODE", "Mã " + code + " đã được dùng");
    }
}
