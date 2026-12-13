package vn.edu.fpt.campusstay.selfservice;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.operations.InspectionService;
import vn.edu.fpt.campusstay.operations.StayService;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Slice 14 spec 3.5 and 4: the manager's changes to a check-out's damage charges, and disputes. Every write locks the
 * leaver's booking first.
 */
@Service
public class DisputeService {

    public record ShareInput(@NotNull Long bookingId, @NotNull @PositiveOrZero @Digits(integer = 12, fraction = 0) BigDecimal amount) {}

    public record SplitInput(@NotNull List<@Valid @NotNull ShareInput> shares, @NotBlank @Size(max = 500) String reason) {}

    public record DisputeInput(@NotBlank @Size(max = 2000) String reason) {}

    public record DisputeView(long reviewBookingId, Instant createdAt) {}

    public record DisputeEntry(long bookingId, String studentCode, String fullName, String reason, Instant createdAt) {}

    public record PhotoMeta(String sha256, Instant capturedAt) {}

    public record DisputeDetail(CheckoutReviewService.ReviewDetail review, List<DamageChargeService.ChargeView> charges,
                                List<DisputeEntry> disputes, Map<String, PhotoMeta> photos) {}

    public enum Action { KEEP, REDUCE, WAIVE }

    public record ChargeDecision(@NotNull Long chargeId, @NotNull Action action,
                                 @PositiveOrZero @Digits(integer = 12, fraction = 0) BigDecimal amount,
                                 @NotBlank @Size(max = 500) String reason) {}

    /** Slice 14 plan ruling 11: the overstay amount is decided like a charge; null keeps it. */
    public record OverstayDecision(@NotNull Action action, @PositiveOrZero @Digits(integer = 12, fraction = 0) BigDecimal amount,
                                   @NotBlank @Size(max = 500) String reason) {}

    public record DecisionInput(@NotNull List<@Valid @NotNull ChargeDecision> charges, @Valid OverstayDecision overstay) {}

    private static final int MIN_REASON = 20;

    private final JdbcClient jdbc;
    private final Clock clock;
    private final StayService stays;
    private final DamageChargeService charges;
    private final CheckoutReviewService reviews;
    private final StaffTaskService tasks;
    private final NotificationService notifications;
    private final AuditService audit;

    public DisputeService(JdbcClient jdbc, Clock clock, StayService stays, DamageChargeService charges,
                          CheckoutReviewService reviews, StaffTaskService tasks, NotificationService notifications,
                          AuditService audit) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.stays = stays;
        this.charges = charges;
        this.reviews = reviews;
        this.tasks = tasks;
        this.notifications = notifications;
        this.audit = audit;
    }

    /**
     * Spec 4.1, plan ruling 2: the leaver disputes their own statement; a roommate disputes, through their own booking,
     * every pending check-out that charges them. One open dispute per (check-out, student), before the deadline.
     */
    @Transactional
    public List<DisputeView> dispute(long studentId, long bookingId, String reason) {
        String why = reason.trim();
        if (why.length() < MIN_REASON) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "REASON_TOO_SHORT",
                    "Lý do khiếu nại cần ít nhất " + MIN_REASON + " ký tự", Map.of("min", MIN_REASON));
        }
        String status = jdbc.sql("SELECT status FROM bookings WHERE id = ? AND student_id = ?").params(bookingId, studentId)
                .query(String.class).optional().orElseThrow(BusinessException::notFound);
        // Own statement (when leaving) plus every pending check-out that charges this booking a share.
        List<Long> targets = jdbc.sql("""
                        SELECT ? WHERE ? = 'CHECKOUT_REVIEW'
                        UNION
                        SELECT c.booking_id FROM damage_charge_shares s JOIN damage_charges c ON c.id = s.charge_id
                        JOIN bookings rb ON rb.id = c.booking_id
                        WHERE s.booking_id = ? AND s.amount > 0 AND c.status IN ('PENDING', 'DISPUTED')
                          AND rb.status = 'CHECKOUT_REVIEW'
                        ORDER BY 1""")
                .params(bookingId, status, bookingId).query(Long.class).list();
        if (targets.isEmpty()) {
            throw new BusinessException(HttpStatus.CONFLICT, "INVALID_STATE", "Không có bảng kê nào đang chờ để khiếu nại");
        }
        Instant now = clock.instant();
        List<DisputeView> out = new ArrayList<>();
        boolean closed = false;
        boolean open = false;
        for (long target : targets) {
            StayService.Locked t = stays.lock(target);
            if (!t.status().equals("CHECKOUT_REVIEW")) {
                continue; // settled between the query and the lock
            }
            Instant due = jdbc.sql("SELECT review_due_at FROM bookings WHERE id = ?").param(target).query(Timestamp.class)
                    .single().toInstant();
            if (!now.isBefore(due)) {
                closed = true;
                continue;
            }
            if (jdbc.sql("""
                            INSERT INTO settlement_disputes (review_booking_id, booking_id, student_id, reason, created_at)
                            VALUES (?, ?, ?, ?, ?) ON CONFLICT DO NOTHING""")
                    .params(target, bookingId, studentId, why, Timestamp.from(now)).update() == 0) {
                open = true;
                continue;
            }
            jdbc.sql("UPDATE checkout_reviews SET disputed_at = coalesce(disputed_at, ?) WHERE booking_id = ?")
                    .params(Timestamp.from(now), target).update();
            jdbc.sql("UPDATE damage_charges SET status = 'DISPUTED' WHERE booking_id = ? AND status = 'PENDING'")
                    .param(target).update();
            tasks.openDispute(jdbc.sql("SELECT room_id FROM bed_spaces WHERE id = ?").param(t.bedSpaceId())
                    .query(Long.class).single(), target);
            audit.record("DISPUTE", AuditTarget.booking(target), null, Map.of("bookingId", bookingId), why);
            out.add(new DisputeView(target, now));
        }
        if (out.isEmpty()) {
            throw open ? new BusinessException(HttpStatus.CONFLICT, "DISPUTE_ALREADY_OPEN", "Bạn đã khiếu nại bảng kê này")
                    : closed ? new BusinessException(HttpStatus.CONFLICT, "DISPUTE_CLOSED", "Đã hết hạn khiếu nại bảng kê này")
                    : new BusinessException(HttpStatus.CONFLICT, "INVALID_STATE", "Không có bảng kê nào đang chờ để khiếu nại");
        }
        return out;
    }

    /** Spec 4.2: both records, the charges, every dispute, and the hash and capture time of every photo. */
    @Transactional(readOnly = true)
    public DisputeDetail detail(long bookingId) {
        CheckoutReviewService.ReviewDetail review = reviews.detail(bookingId);
        List<DisputeEntry> disputes = jdbc.sql("""
                        SELECT d.booking_id, s.student_code, s.full_name, d.reason, d.created_at FROM settlement_disputes d
                        JOIN students s ON s.id = d.student_id WHERE d.review_booking_id = ? ORDER BY d.id""")
                .param(bookingId).query(DisputeEntry.class).list();
        List<String> ids = new ArrayList<>();
        for (InspectionService.RecordView r : new InspectionService.RecordView[] {review.checkIn(), review.checkOut()}) {
            if (r != null) {
                ids.addAll(r.photoIds());
            }
        }
        if (review.review() != null) {
            ids.addAll(review.review().photoIds());
        }
        Map<String, PhotoMeta> photos = new LinkedHashMap<>();
        if (!ids.isEmpty()) {
            jdbc.sql("SELECT id::text, sha256, captured_at FROM uploaded_files WHERE id::text IN (:ids)").param("ids", ids)
                    .query((rs, n) -> photos.put(rs.getString(1), new PhotoMeta(rs.getString(2),
                            rs.getTimestamp(3) == null ? null : rs.getTimestamp(3).toInstant())))
                    .list();
        }
        return new DisputeDetail(review, charges.charges(bookingId), disputes, photos);
    }

    /**
     * Spec 4.3: the manager decides every disputed charge (keep, reduce, waive), which is final, and the check-out
     * settles at once (trigger DISPUTE_DECIDED); everyone with a share hears the result.
     */
    @Transactional
    public StayService.Settlement decide(long bookingId, DecisionInput in) {
        StayService.Locked b = stays.lock(bookingId);
        StayService.requireStatus(b, "CHECKOUT_REVIEW");
        if (!jdbc.sql("SELECT disputed_at IS NOT NULL FROM checkout_reviews WHERE booking_id = ?").param(bookingId)
                .query(Boolean.class).optional().orElse(false)) {
            throw new BusinessException(HttpStatus.CONFLICT, "INVALID_STATE", "Bảng kê này không có khiếu nại");
        }
        Map<Long, DamageChargeService.ChargeView> disputed = new LinkedHashMap<>();
        charges.charges(bookingId).stream().filter(c -> c.status().equals("DISPUTED")).forEach(c -> disputed.put(c.id(), c));
        Map<Long, ChargeDecision> decisions = new LinkedHashMap<>();
        for (ChargeDecision d : in.charges()) {
            if (!disputed.containsKey(d.chargeId()) || decisions.put(d.chargeId(), d) != null) {
                throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "VALIDATION_ERROR",
                        "Mỗi khoản đang khiếu nại chỉ có một quyết định", Map.of("chargeId", d.chargeId()));
            }
        }
        List<Long> missing = disputed.keySet().stream().filter(id -> !decisions.containsKey(id)).toList();
        if (!missing.isEmpty()) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "DECISION_MISSING",
                    "Còn khoản đang khiếu nại chưa có quyết định", Map.of("chargeIds", missing));
        }
        Timestamp now = Timestamp.from(clock.instant());
        List<Map<String, Object>> log = new ArrayList<>();
        boolean leaverShareChanged = false;
        for (ChargeDecision d : decisions.values()) {
            DamageChargeService.ChargeView c = disputed.get(d.chargeId());
            BigDecimal[] old = c.shares().stream().map(DamageChargeService.ShareView::amount).toArray(BigDecimal[]::new);
            long[] ids = c.shares().stream().mapToLong(DamageChargeService.ShareView::bookingId).toArray();
            BigDecimal current = Arrays.stream(old).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal[] next = switch (d.action()) {
                case KEEP -> old;
                case WAIVE -> DamageSplit.scale(BigDecimal.ZERO, old, ids);
                case REDUCE -> {
                    if (d.amount() == null || d.amount().compareTo(current) >= 0) {
                        throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "VALIDATION_ERROR",
                                "Số tiền giảm phải nhỏ hơn " + CheckoutReviewService.vnd(current) + " ₫",
                                Map.of("chargeId", d.chargeId()));
                    }
                    yield DamageSplit.scale(d.amount(), old, ids);
                }
            };
            Map<Long, BigDecimal> amounts = new LinkedHashMap<>();
            for (int k = 0; k < ids.length; k++) {
                amounts.put(ids[k], next[k]);
                leaverShareChanged |= ids[k] == bookingId && next[k].compareTo(old[k]) != 0;
            }
            charges.setShares(c.id(), amounts);
            jdbc.sql("""
                            UPDATE damage_charges SET status = ?, decision_reason = ?, decided_by = ?, decided_at = ?
                            WHERE id = ?""")
                    .params(d.action() == Action.WAIVE ? "WAIVED" : "DECIDED", d.reason().trim(), CurrentUser.id(), now, c.id())
                    .update();
            log.add(Map.of("chargeId", c.id(), "item", c.itemCode(), "action", d.action().name(), "before", current,
                    "after", Arrays.stream(next).reduce(BigDecimal.ZERO, BigDecimal::add), "reason", d.reason().trim()));
        }
        if (leaverShareChanged) { // plan ruling 4: a KEEP, or a roommate-only change, leaves the clerk's amount
            reviews.clearHandSetDamage(bookingId);
        }
        String chargeResult = describe(log); // roommates read this one: the overstay is the leaver's own debt
        if (in.overstay() != null) {
            log.add(decideOverstay(bookingId, in.overstay()));
        }
        jdbc.sql("UPDATE settlement_disputes SET decided_at = ? WHERE review_booking_id = ? AND decided_at IS NULL")
                .params(now, bookingId).update();
        tasks.closeDispute(bookingId);
        audit.record("DISPUTE_DECISION", AuditTarget.booking(bookingId), null, Map.of("charges", log),
                Stream.concat(decisions.values().stream().map(d -> d.reason().trim()),
                        Stream.ofNullable(in.overstay()).map(o -> o.reason().trim())).collect(Collectors.joining("; ")));
        StayService.Settlement done = reviews.finalizeSettlement(bookingId, "DISPUTE_DECIDED");
        Set<Long> told = new LinkedHashSet<>();
        told.add(b.studentId());
        charges.charges(bookingId).forEach(c -> c.shares().forEach(s -> told.add(s.studentId())));
        String result = describe(log);
        told.forEach(s -> notifications.notify(s, "Kết quả khiếu nại",
                "Quản lý ký túc xá đã quyết định khiếu nại bảng kê trả phòng: " + (s == b.studentId() ? result : chargeResult)
                        + ". Quyết định này là cuối cùng."));
        return done;
    }

    /** Plan ruling 11: the manager's overstay amount, kept on the review and read by the settlement. */
    private Map<String, Object> decideOverstay(long bookingId, OverstayDecision o) {
        BigDecimal current = jdbc.sql("""
                        SELECT coalesce(overstay_override, CAST(statement ->> 'overstayAmount' AS numeric), 0)
                        FROM checkout_reviews WHERE booking_id = ?""").param(bookingId).query(BigDecimal.class).single();
        BigDecimal next = switch (o.action()) {
            case KEEP -> current;
            case WAIVE -> BigDecimal.ZERO;
            case REDUCE -> {
                if (o.amount() == null || o.amount().compareTo(current) >= 0) {
                    throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "VALIDATION_ERROR",
                            "Số tiền quá hạn mới phải nhỏ hơn " + CheckoutReviewService.vnd(current) + " ₫");
                }
                yield o.amount();
            }
        };
        jdbc.sql("UPDATE checkout_reviews SET overstay_override = ?, overstay_reason = ? WHERE booking_id = ?")
                .params(next, o.reason().trim(), bookingId).update();
        return Map.of("item", "Tiền ở quá hạn", "action", o.action().name(), "before", current, "after", next,
                "reason", o.reason().trim());
    }

    private static String describe(List<Map<String, Object>> log) {
        return log.isEmpty() ? "giữ nguyên bảng kê" : log.stream().map(l -> l.get("item") + ": "
                + label((String) l.get("action")) + ", còn " + CheckoutReviewService.vnd((BigDecimal) l.get("after")) + " ₫")
                .collect(Collectors.joining("; "));
    }

    private static String label(String action) {
        return switch (action) {
            case "KEEP" -> "giữ nguyên";
            case "REDUCE" -> "giảm";
            default -> "miễn";
        };
    }

    /**
     * Spec 3.5, plan ruling 7: a PENDING charge split again among those who already have a share; the total may only
     * shrink (a partial waiver). The leaver gets the statement again with a fresh deadline.
     */
    @Transactional
    public DamageChargeService.ChargeView editSplit(long leaverBookingId, long chargeId, SplitInput in) {
        StayService.Locked b = stays.lock(leaverBookingId);
        StayService.requireStatus(b, "CHECKOUT_REVIEW");
        DamageChargeService.ChargeView c = charge(leaverBookingId, chargeId);
        if (!c.status().equals("PENDING")) {
            throw new BusinessException(HttpStatus.CONFLICT, "INVALID_STATE",
                    "Khoản này đang khiếu nại hoặc đã chốt, không sửa cách chia được");
        }
        Map<Long, BigDecimal> before = new LinkedHashMap<>();
        Map<Long, Long> studentOf = new LinkedHashMap<>();
        c.shares().forEach(s -> {
            before.put(s.bookingId(), s.amount());
            studentOf.put(s.bookingId(), s.studentId());
        });
        Map<Long, BigDecimal> after = new LinkedHashMap<>(before);
        Set<Long> seen = new LinkedHashSet<>();
        for (ShareInput s : in.shares()) {
            if (!seen.add(s.bookingId())) {
                throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "DUPLICATE_SHARE",
                        "Mỗi người chỉ có một phần", Map.of("bookingId", s.bookingId()));
            }
            if (!before.containsKey(s.bookingId())) {
                throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "VALIDATION_ERROR",
                        "Chỉ chia giữa những người đã có phần", Map.of("bookingId", s.bookingId()));
            }
            after.put(s.bookingId(), s.amount());
        }
        if (after.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add).compareTo(c.total()) > 0) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "SHARES_EXCEED_TOTAL",
                    "Tổng các phần vượt quá tiền bồi thường " + CheckoutReviewService.vnd(c.total()) + " ₫");
        }
        charges.setShares(chargeId, after);
        String reason = in.reason().trim();
        reviews.resend(b, "Quản lý đã sửa cách chia bồi thường " + c.itemName() + ": " + reason,
                before.containsKey(b.id()) && after.get(b.id()).compareTo(before.get(b.id())) != 0);
        after.forEach((booking, amount) -> {
            if (booking != b.id() && amount.compareTo(before.get(booking)) != 0) {
                notifications.notify(studentOf.get(booking), "Cách chia bồi thường đã thay đổi",
                        "Phần bồi thường " + c.itemName() + " của bạn đổi từ " + CheckoutReviewService.vnd(before.get(booking))
                                + " ₫ thành " + CheckoutReviewService.vnd(amount) + " ₫. Lý do: " + reason + ".");
            }
        });
        audit.record("DAMAGE_SPLIT_EDIT", AuditTarget.booking(leaverBookingId), Map.of("chargeId", chargeId, "shares", before),
                Map.of("chargeId", chargeId, "shares", after), reason);
        return charge(leaverBookingId, chargeId);
    }

    private DamageChargeService.ChargeView charge(long leaverBookingId, long chargeId) {
        return charges.charges(leaverBookingId).stream().filter(x -> x.id() == chargeId).findFirst()
                .orElseThrow(BusinessException::notFound);
    }
}
