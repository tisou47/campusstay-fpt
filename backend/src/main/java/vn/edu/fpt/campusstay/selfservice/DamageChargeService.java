package vn.edu.fpt.campusstay.selfservice;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.common.ClockConfig;
import vn.edu.fpt.campusstay.operations.InspectionService;
import vn.edu.fpt.campusstay.operations.StayService;
import vn.edu.fpt.campusstay.payment.InvoiceService;
import vn.edu.fpt.campusstay.registration.BookingStatuses;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Slice 14 spec 3: every damage of a check-out (personal or shared) is a {@code damage_charges} row with its shares,
 * made when the clerk confirms the review and invoiced when the leaver's booking settles. Callers hold the leaver's
 * booking lock; {@link #create} then locks the room, so one shared damage is never charged twice (plan ruling 6).
 */
@Service
public class DamageChargeService {

    public record ShareDraft(long studentId, long bookingId, BigDecimal amount) {}

    public record ChargeDraft(String itemCode, String itemName, String scope, BigDecimal total, List<ShareDraft> shares) {}

    public record ShareView(long bookingId, long studentId, String studentCode, String fullName, BigDecimal amount,
                            Long invoiceId, boolean leaver) {}

    public record ChargeView(long id, String itemCode, String itemName, String scope, BigDecimal total, String status,
                             String decisionReason, List<ShareView> shares) {}

    private record Payer(long id, long studentId) {}

    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy").withZone(ClockConfig.ZONE);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final JdbcClient jdbc;
    private final Clock clock;
    private final InspectionService inspections;
    private final InvoiceService invoices;
    private final NotificationService notifications;
    private final AuditService audit;

    public DamageChargeService(JdbcClient jdbc, Clock clock, InspectionService inspections, InvoiceService invoices,
                               NotificationService notifications, AuditService audit) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.inspections = inspections;
        this.invoices = invoices;
        this.notifications = notifications;
        this.audit = audit;
    }

    /** Spec 3.1–3.3: the charges the final item list makes, without writing. */
    public List<ChargeDraft> draft(StayService.Locked leaver, List<InspectionService.Item> finalItems) {
        Set<String> okBefore = okCodes(leaver.id());
        long room = roomOf(leaver);
        Map<String, String> scopes = jdbc.sql("SELECT code, scope FROM inspection_items").query()
                .listOfRows().stream().collect(Collectors.toMap(r -> (String) r.get("code"), r -> (String) r.get("scope")));
        List<ChargeDraft> out = new ArrayList<>();
        for (InspectionService.Item i : finalItems) {
            if (i.condition() == InspectionService.Condition.OK || !okBefore.contains(i.code())) {
                continue;
            }
            if (!"SHARED".equals(scopes.get(i.code()))) {
                out.add(new ChargeDraft(i.code(), i.name(), "PERSONAL", i.damagePrice(),
                        List.of(new ShareDraft(leaver.studentId(), leaver.id(), i.damagePrice()))));
                continue;
            }
            if (alreadyCharged(room, i.code())) {
                continue;
            }
            // Spec 3.2: everyone staying, but not who moved in with the item already broken.
            List<Payer> payers = jdbc.sql("""
                            SELECT bk.id, bk.student_id FROM bookings bk JOIN bed_spaces bs ON bs.id = bk.bed_space_id
                            WHERE bs.room_id = ? AND bk.status IN (""" + BookingStatuses.STAYING_SQL + ") ORDER BY bk.id")
                    .param(room).query(Payer.class).list().stream()
                    .filter(p -> p.id() == leaver.id() || okCodes(p.id()).contains(i.code())
                            || inspections.baseline(p.id()).isEmpty())
                    .toList();
            BigDecimal[] amounts = DamageSplit.equal(i.damagePrice(), payers.stream().mapToLong(Payer::id).toArray());
            List<ShareDraft> shares = new ArrayList<>();
            for (int k = 0; k < payers.size(); k++) {
                shares.add(new ShareDraft(payers.get(k).studentId(), payers.get(k).id(), amounts[k]));
            }
            out.add(new ChargeDraft(i.code(), i.name(), "SHARED", i.damagePrice(), shares));
        }
        return out;
    }

    /** The leaver's part of {@code drafts}. */
    public static BigDecimal own(StayService.Locked leaver, List<ChargeDraft> drafts) {
        return drafts.stream().flatMap(d -> d.shares().stream()).filter(s -> s.bookingId() == leaver.id())
                .map(ShareDraft::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * Writes the drafts; locks the room first and skips a shared damage charged meanwhile by another leaver of the
     * room (plan ruling 6). Returns what it wrote.
     */
    public List<ChargeDraft> create(StayService.Locked leaver, List<ChargeDraft> drafts) {
        long room = roomOf(leaver);
        jdbc.sql("SELECT id FROM rooms WHERE id = ? FOR NO KEY UPDATE").param(room).query(Long.class).single();
        List<ChargeDraft> written = new ArrayList<>();
        Timestamp now = Timestamp.from(clock.instant());
        for (ChargeDraft d : drafts) {
            if (d.scope().equals("SHARED") && alreadyCharged(room, d.itemCode())) {
                continue;
            }
            long id = jdbc.sql("""
                            INSERT INTO damage_charges (booking_id, room_id, item_code, item_name, scope, total_amount, created_at)
                            VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING id""")
                    .params(leaver.id(), room, d.itemCode(), d.itemName(), d.scope(), d.total(), now).query(Long.class).single();
            for (ShareDraft s : d.shares()) {
                jdbc.sql("INSERT INTO damage_charge_shares (charge_id, student_id, booking_id, amount) VALUES (?, ?, ?, ?)")
                        .params(id, s.studentId(), s.bookingId(), s.amount()).update();
            }
            written.add(d);
        }
        return written;
    }

    /** Spec 3.6: roommates hear of their share and the deadline to dispute; each shared charge is audited. */
    public void announce(StayService.Locked leaver, List<ChargeDraft> written, Instant due) {
        String label = roomLabel(leaver);
        for (ChargeDraft d : written) {
            if (!d.scope().equals("SHARED")) {
                continue;
            }
            audit.record("DAMAGE_CHARGE_CREATE", AuditTarget.booking(leaver.id()), null,
                    Map.of("item", d.itemCode(), "total", d.total(), "shares", shareMap(d.shares())), null);
            for (ShareDraft s : d.shares()) {
                if (s.bookingId() != leaver.id() && s.amount().signum() > 0) {
                    notifications.notify(s.studentId(), "Bồi thường đồ dùng chung",
                            d.itemName() + " phòng " + label + " bị hỏng hoặc mất, tổng bồi thường " + vnd(d.total())
                                    + " ₫ chia cho những người đang ở. Phần của bạn " + vnd(s.amount())
                                    + " ₫. Nếu không đồng ý, hãy khiếu nại trước " + WHEN.format(due) + ".");
                }
            }
        }
    }

    /** The leaver's share of their booking's charges, waived ones aside. */
    public BigDecimal ownDamage(long leaverBookingId) {
        return jdbc.sql("""
                        SELECT coalesce(sum(s.amount), 0) FROM damage_charge_shares s JOIN damage_charges c ON c.id = s.charge_id
                        WHERE c.booking_id = ? AND s.booking_id = ? AND c.status <> 'WAIVED'""")
                .params(leaverBookingId, leaverBookingId).query(BigDecimal.class).single();
    }

    public List<ChargeView> charges(long leaverBookingId) {
        record Row(long id, String itemCode, String itemName, String scope, BigDecimal totalAmount, String status,
                   String decisionReason) {}
        List<Row> rows = jdbc.sql("""
                        SELECT id, item_code, item_name, scope, total_amount, status, decision_reason FROM damage_charges
                        WHERE booking_id = ? ORDER BY id""").param(leaverBookingId).query(Row.class).list();
        Map<Long, List<ShareView>> shares = new LinkedHashMap<>();
        jdbc.sql("""
                        SELECT s.charge_id, s.booking_id, s.student_id, st.student_code, st.full_name, s.amount, s.invoice_id
                        FROM damage_charge_shares s JOIN damage_charges c ON c.id = s.charge_id
                        JOIN students st ON st.id = s.student_id WHERE c.booking_id = ? ORDER BY s.booking_id""")
                .param(leaverBookingId).query((rs, n) -> {
                    shares.computeIfAbsent(rs.getLong(1), k -> new ArrayList<>()).add(new ShareView(rs.getLong(2),
                            rs.getLong(3), rs.getString(4), rs.getString(5), rs.getBigDecimal(6),
                            (Long) rs.getObject(7, Long.class), rs.getLong(2) == leaverBookingId));
                    return null;
                }).list();
        return rows.stream().map(r -> new ChargeView(r.id(), r.itemCode(), r.itemName(), r.scope(), r.totalAmount(),
                r.status(), r.decisionReason(), shares.getOrDefault(r.id(), List.of()))).toList();
    }

    /**
     * Spec 3.3, at the leaver's settlement: each other share becomes a DAMAGE invoice of that student on their own
     * booking; the leaver's share points at their own DAMAGE invoice (plan ruling 9); charges become ISSUED. A room
     * change calls it at once: the leaver has no settlement to wait for.
     */
    public void issue(StayService.Locked leaver, Long leaverInvoiceId) {
        record Row(long shareId, long bookingId, long studentId, BigDecimal amount, String itemName, String status) {}
        List<Row> rows = jdbc.sql("""
                        SELECT s.id AS share_id, s.booking_id, s.student_id, s.amount, c.item_name, c.status
                        FROM damage_charge_shares s JOIN damage_charges c ON c.id = s.charge_id
                        WHERE c.booking_id = ? ORDER BY c.id, s.booking_id""").param(leaver.id()).query(Row.class).list();
        String label = roomLabel(leaver);
        LocalDate left = jdbc.sql("SELECT check_out_date FROM bookings WHERE id = ?").param(leaver.id())
                .query(LocalDate.class).single();
        for (Row r : rows) {
            Long invoiceId;
            if (r.status().equals("WAIVED")) {
                continue; // lát 23, lỗi 69: phần đã miễn không có hóa đơn
            } else if (r.bookingId() == leaver.id()) {
                invoiceId = leaverInvoiceId;
            } else if (r.amount().signum() > 0) {
                long term = jdbc.sql("SELECT term_id FROM bookings WHERE id = ?").param(r.bookingId()).query(Long.class).single();
                invoiceId = invoices.createCharge(r.studentId(), term, r.bookingId(), "DAMAGE",
                        "Bồi thường " + r.itemName() + " phòng " + label + " ngày " + DAY.format(left), r.amount(),
                        clock.instant().plus(Duration.ofDays(14)));
                notifications.notify(r.studentId(), "Hóa đơn bồi thường đồ dùng chung",
                        "Hóa đơn bồi thường " + r.itemName() + " phòng " + label + ": " + vnd(r.amount()) + " ₫, hạn 14 ngày.");
            } else {
                continue;
            }
            jdbc.sql("UPDATE damage_charge_shares SET invoice_id = ? WHERE id = ?").params(invoiceId, r.shareId()).update();
        }
        jdbc.sql("UPDATE damage_charges SET status = 'ISSUED' WHERE booking_id = ? AND status <> 'WAIVED'")
                .param(leaver.id()).update();
    }

    /** New amounts for existing shares of a charge (booking id → amount). */
    void setShares(long chargeId, Map<Long, BigDecimal> amounts) {
        amounts.forEach((booking, amount) -> jdbc.sql(
                        "UPDATE damage_charge_shares SET amount = ? WHERE charge_id = ? AND booking_id = ?")
                .params(amount, chargeId, booking).update());
    }

    // ---------------------------------------------------------------- helpers

    /**
     * Spec 3.1.2, plan ruling 5: the room's item was charged (waived counts too) and no booking of the room has since
     * checked in recording it OK.
     */
    private boolean alreadyCharged(long room, String code) {
        return jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM damage_charges c WHERE c.room_id = :room AND c.item_code = :code
                            AND NOT EXISTS (SELECT 1 FROM inspection_records r JOIN bookings bk ON bk.id = r.booking_id
                                JOIN bed_spaces bs ON bs.id = bk.bed_space_id
                                WHERE bs.room_id = :room AND r.kind = 'CHECK_IN' AND r.created_at > c.created_at
                                  AND r.items @> jsonb_build_array(jsonb_build_object('code', CAST(:code AS text), 'condition', 'OK'))))""")
                .param("room", room).param("code", code).query(Boolean.class).single();
    }

    private Set<String> okCodes(long bookingId) {
        return inspections.baseline(bookingId).stream().filter(i -> i.condition() == InspectionService.Condition.OK)
                .map(InspectionService.Item::code).collect(Collectors.toSet());
    }

    private long roomOf(StayService.Locked b) {
        return jdbc.sql("SELECT room_id FROM bed_spaces WHERE id = ?").param(b.bedSpaceId()).query(Long.class).single();
    }

    private String roomLabel(StayService.Locked b) {
        return jdbc.sql("""
                        SELECT bu.code || '-' || r.room_number FROM bed_spaces bs JOIN rooms r ON r.id = bs.room_id
                        JOIN buildings bu ON bu.id = r.building_id WHERE bs.id = ?""")
                .param(b.bedSpaceId()).query(String.class).single();
    }

    static Map<String, BigDecimal> shareMap(List<ShareDraft> shares) {
        Map<String, BigDecimal> m = new LinkedHashMap<>();
        shares.forEach(s -> m.put(String.valueOf(s.bookingId()), s.amount()));
        return m;
    }

    private static String vnd(BigDecimal amount) {
        return CheckoutReviewService.vnd(amount);
    }
}
