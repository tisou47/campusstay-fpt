package vn.edu.fpt.campusstay.inventory;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.common.BusinessException;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Per-term room type prices (table term_room_prices, plain SQL: a composite-key join table). */
@Service
public class TermPriceService {

    public record RoomTypeRef(long id, String code, String name) {}

    public record PriceView(long roomTypeId, String roomTypeCode, String roomTypeName, boolean roomTypeActive,
                            BigDecimal price) {}

    private static final String UPSERT_CONFLICT = " " + """
             ON CONFLICT (term_id, room_type_id)
             DO UPDATE SET price = EXCLUDED.price, updated_at = now(), updated_by = EXCLUDED.updated_by""";

    private final JdbcClient jdbc;
    private final AcademicTermRepository terms;
    private final AuditService audit;

    public TermPriceService(JdbcClient jdbc, AcademicTermRepository terms, AuditService audit) {
        this.audit = audit;
        this.jdbc = jdbc;
        this.terms = terms;
    }

    /** Every room type, with its price in the term or null. */
    @Transactional(readOnly = true)
    public List<PriceView> list(long termId) {
        find(termId);
        return jdbc.sql("""
                        SELECT rt.id AS room_type_id, rt.code AS room_type_code, rt.name AS room_type_name,
                               rt.active AS room_type_active, p.price
                        FROM room_types rt
                        LEFT JOIN term_room_prices p ON p.room_type_id = rt.id AND p.term_id = ?
                        ORDER BY rt.code""")
                .param(termId).query(PriceView.class).list();
    }

    /** Upserts the given prices; room types not listed keep theirs. */
    @Transactional
    public List<PriceView> put(long termId, List<TermController.PriceRequest> items) {
        TermService.requireEditable(find(termId));
        List<Long> ids = items.stream().map(TermController.PriceRequest::roomTypeId).distinct().toList();
        long known = ids.isEmpty() ? 0 : jdbc.sql("SELECT count(*) FROM room_types WHERE id IN (:ids)")
                .param("ids", ids).query(Long.class).single();
        if (known != ids.size()) {
            throw BusinessException.notFound();
        }
        Map<String, BigDecimal> before = lockPrices(termId);
        for (TermController.PriceRequest item : items) {
            if (item.price() == null) {
                clear(termId, item.roomTypeId());
                continue;
            }
            jdbc.sql("INSERT INTO term_room_prices (term_id, room_type_id, price, updated_by) VALUES (?, ?, ?, ?)"
                            + UPSERT_CONFLICT)
                    .params(termId, item.roomTypeId(), item.price(), CurrentUser.id()).update();
        }
        auditChange(termId, before, null);
        return list(termId);
    }

    /** Removes a price (lát 26 dòng 4), unless an application in the term already uses it. */
    private void clear(long termId, long roomTypeId) {
        boolean used = jdbc.sql("SELECT EXISTS (SELECT 1 FROM room_applications WHERE term_id = ? AND room_type_id = ?)")
                .params(termId, roomTypeId).query(Boolean.class).single();
        if (used) {
            String code = jdbc.sql("SELECT code FROM room_types WHERE id = ?").param(roomTypeId).query(String.class).single();
            throw new BusinessException(HttpStatus.CONFLICT, "PRICE_IN_USE",
                    "Đã có đơn đăng ký dùng giá của loại phòng " + code + " trong kỳ này nên không bỏ giá được");
        }
        jdbc.sql("DELETE FROM term_room_prices WHERE term_id = ? AND room_type_id = ?").params(termId, roomTypeId).update();
    }

    /** Copies every price of the source into the target, overwriting the target's; returns rows copied. */
    @Transactional
    public int copy(long targetId, long sourceId) {
        if (targetId == sourceId) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "SAME_TERM", "Không thể chép giá từ chính kỳ này");
        }
        AcademicTerm source = find(sourceId);
        TermService.requireEditable(find(targetId));
        Map<String, BigDecimal> before = lockPrices(targetId);
        int copied = jdbc.sql("""
                        INSERT INTO term_room_prices (term_id, room_type_id, price, updated_by)
                        SELECT CAST(? AS BIGINT), room_type_id, price, CAST(? AS BIGINT) FROM term_room_prices WHERE term_id = ?""" + UPSERT_CONFLICT)
                .params(targetId, CurrentUser.id(), sourceId).update();
        auditChange(targetId, before, "Chép giá từ kỳ " + source.getName());
        return copied;
    }

    /** Prices by room type code, with the term row locked so two managers saving at once each log the true "before". */
    private Map<String, BigDecimal> lockPrices(long termId) {
        // NO KEY: registrations referencing the term are not blocked.
        jdbc.sql("SELECT id FROM academic_terms WHERE id = ? FOR NO KEY UPDATE").param(termId).query(Long.class).single();
        return pricesByCode(termId);
    }

    private Map<String, BigDecimal> pricesByCode(long termId) {
        Map<String, BigDecimal> out = new LinkedHashMap<>();
        list(termId).forEach(p -> out.put(p.roomTypeCode(), p.price()));
        return out;
    }

    /** One row holding only the room types whose price changed (null: had none); nothing when none did. */
    private void auditChange(long termId, Map<String, BigDecimal> before, String reason) {
        Map<String, BigDecimal> after = pricesByCode(termId);
        after.keySet().removeIf(code -> Objects.equals(before.get(code), after.get(code)));
        before.keySet().retainAll(after.keySet());
        if (!after.isEmpty()) {
            audit.record("TERM_PRICE_UPDATE", AuditTarget.term(termId), before, after, reason);
        }
    }

    /** Active room types that have at least one room but no price in the term. */
    public List<RoomTypeRef> missingPriceRoomTypes(long termId) {
        return jdbc.sql("""
                        SELECT rt.id, rt.code, rt.name FROM room_types rt
                        WHERE rt.active
                          AND EXISTS (SELECT 1 FROM rooms r WHERE r.room_type_id = rt.id)
                          AND NOT EXISTS (SELECT 1 FROM term_room_prices p WHERE p.term_id = ? AND p.room_type_id = rt.id)
                        ORDER BY rt.code""")
                .param(termId).query(RoomTypeRef.class).list();
    }

    private AcademicTerm find(long termId) {
        return terms.findById(termId).orElseThrow(BusinessException::notFound);
    }
}
