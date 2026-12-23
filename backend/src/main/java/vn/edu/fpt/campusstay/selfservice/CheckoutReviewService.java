package vn.edu.fpt.campusstay.selfservice;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.fpt.campusstay.asset.RoomAssetService;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.common.ClockConfig;
import vn.edu.fpt.campusstay.operations.FileStorage;
import vn.edu.fpt.campusstay.operations.InspectionService;
import vn.edu.fpt.campusstay.operations.LeaveReason;
import vn.edu.fpt.campusstay.operations.StayService;
import vn.edu.fpt.campusstay.settings.SettingKey;
import vn.edu.fpt.campusstay.settings.SettingsService;

import java.math.BigDecimal;
import java.sql.Array;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.text.NumberFormat;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Slice 13 spec 6.3–6.5: the clerk reviews a check-out and sends the student a statement; the student's accept, or
 * the deadline, settles it once, recomputed at that moment (BA 9.4). Every write locks the booking row first.
 */
@Service
public class CheckoutReviewService {

    /**
     * {@code items}: the full list after the clerk's edits; {@code photoIds}: general staff photos (v1 upload);
     * {@code itemPhotoIds}: item code → photos of that item, one at least for each damage the clerk added (lát 26 dòng 67).
     */
    public record ReviewInput(@NotNull List<InspectionService.@Valid @NotNull ItemInput> items, List<UUID> photoIds,
                              @PositiveOrZero @Digits(integer = 12, fraction = 0) BigDecimal damageAmount,
                              @Size(max = 500) String damageReason, @Size(max = 1000) String note,
                              LeaveReason leaveReason, Map<String, List<@NotNull UUID>> itemPhotoIds) {

        List<UUID> photosOf(String code) {
            return itemPhotoIds == null ? List.of() : itemPhotoIds.getOrDefault(code, List.of());
        }
    }

    public record ReviewView(List<InspectionService.Item> items, List<String> photoIds, BigDecimal damageAmount,
                             String damageReason, StayService.Settlement statement, Instant dueAt, Instant reviewedAt,
                             Map<String, List<String>> itemPhotos) {}

    public record ReviewDetail(StayService.BookingView booking, InspectionService.RecordView checkIn,
                               InspectionService.RecordView checkOut, ReviewView review) {}

    /** {@code items}, {@code photoIds}: what the clerk confirmed (slice 17). {@code waivedItems}: codes the manager let go (slice 18). */
    public record StudentSettlement(String bookingStatus, StayService.Settlement statement, Instant dueAt,
                                    StayService.Settlement finalSettlement, Instant disputedAt,
                                    List<InspectionService.Item> items, List<String> photoIds,
                                    List<String> waivedItems, Instant reviewedAt, String damageReason) {}

    private record Row(String items, String[] photos, BigDecimal damageAmount, String damageReason, String note,
                       String statement, String finalStatement, Instant reviewedAt, Instant dueAt, boolean legacyDamage,
                       Instant disputedAt, BigDecimal overstayOverride, String leaveReason, Instant resentAt,
                       String itemPhotos) {

        /** The statement version the student accepts against (lát 23, BA 14/12/2026). */
        Instant version() {
            return resentAt != null ? resentAt : reviewedAt;
        }
    }

    private static final int OVERSTAY_REASON_MIN = 20;

    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy").withZone(ClockConfig.ZONE);

    private final JdbcClient jdbc;
    private final Clock clock;
    private final JsonMapper json;
    private final SettingsService settings;
    private final StayService stays;
    private final InspectionService inspections;
    private final FileStorage files;
    private final StaffTaskService tasks;
    private final NotificationService notifications;
    private final AuditService audit;
    private final DamageChargeService charges;
    private final RoomAssetService assets;

    public CheckoutReviewService(JdbcClient jdbc, Clock clock, JsonMapper json, SettingsService settings, StayService stays,
                                 InspectionService inspections, FileStorage files, StaffTaskService tasks,
                                 NotificationService notifications, AuditService audit, DamageChargeService charges,
                                 RoomAssetService assets) {
        this.assets = assets;
        this.charges = charges;
        this.jdbc = jdbc;
        this.clock = clock;
        this.json = json;
        this.settings = settings;
        this.stays = stays;
        this.inspections = inspections;
        this.files = files;
        this.tasks = tasks;
        this.notifications = notifications;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public ReviewDetail detail(long bookingId) {
        StayService.BookingView booking = stays.get(bookingId);
        List<InspectionService.RecordView> records = inspections.forBooking(bookingId);
        Function<String, InspectionService.RecordView> last = kind -> records.stream().filter(r -> r.kind().equals(kind))
                .reduce((x, y) -> y).orElse(null);
        return new ReviewDetail(booking, last.apply("CHECK_IN"), last.apply("CHECK_OUT"), row(bookingId).map(this::view).orElse(null));
    }

    /** The statement the clerk would send, without writing anything. */
    @Transactional(readOnly = true)
    public StayService.Settlement preview(long bookingId, ReviewInput in) {
        StayService.Locked b = stays.find(bookingId);
        StayService.requireStatus(b, "CHECKOUT_PENDING");
        LeaveReason leaveReason = stays.leaveReason(b, leaveDate(bookingId), in.leaveReason());
        List<InspectionService.Item> items = reviewItems(b, in);
        files.requireReviewPhotos(in.photoIds(), in.itemPhotoIds());
        BigDecimal own = DamageChargeService.own(b, charges.draft(b, items));
        return stays.plan(b, basis(items, own, in.damageAmount(), in.damageReason(), in.note(), leaveReason),
                        leaveDate(bookingId), false)
                .settlement();
    }

    /** Spec 6.3: the clerk confirms the review; the student gets the statement and DISPUTE_HOURS to accept it. */
    @Transactional
    public ReviewDetail confirm(long bookingId, ReviewInput in) {
        StayService.Locked b = stays.lock(bookingId);
        StayService.requireStatus(b, "CHECKOUT_PENDING");
        LeaveReason leaveReason = stays.leaveReason(b, leaveDate(bookingId), in.leaveReason());
        List<InspectionService.Item> items = reviewItems(b, in);
        String[] photos = files.requireReviewPhotos(in.photoIds(), in.itemPhotoIds()); // every staff photo, so the student and app 1.2.1 see them
        List<DamageChargeService.ChargeDraft> written = charges.create(b, charges.draft(b, items));
        StayService.Settlement statement = withStatus(stays.plan(b, basis(items, charges.ownDamage(bookingId),
                in.damageAmount(), in.damageReason(), in.note(), leaveReason), leaveDate(bookingId), false).settlement(),
                "CHECKOUT_REVIEW");
        Instant due = sendStatement(b, items, photos, in.itemPhotoIds() == null ? Map.of() : in.itemPhotoIds(), in.damageAmount(),
                in.damageReason(), in.note(), statement);
        assets.applyRecord(b.bedSpaceId(), items, true, jdbc.sql(
                        "SELECT id FROM inspection_records WHERE booking_id = ? AND kind = 'CHECK_OUT' ORDER BY id DESC LIMIT 1")
                .param(bookingId).query(Long.class).optional().orElse(null));
        tasks.markInspected(bookingId);
        audit.record("CHECKOUT_REVIEW_CONFIRM", AuditTarget.booking(bookingId), Map.of("status", "CHECKOUT_PENDING"),
                leave(statement, Map.of("status", "CHECKOUT_REVIEW", "dueAt", due.toString(), "roomRefundAmount", statement.roomRefundAmount())),
                null);
        charges.announce(b, written, due);
        return detail(bookingId);
    }

    /** The numbers of {@link #staffCheckOut} without writing anything (the form shows them before the clerk confirms). */
    @Transactional(readOnly = true)
    public StayService.Settlement previewStaffCheckOut(long bookingId, StayService.CheckOutInput in) {
        StayService.Locked b = stays.find(bookingId);
        StayService.Settlement forced = stays.forcedLeave(b, false);
        if (forced != null) {
            return forced;
        }
        StayService.requireStatus(b, "CHECKED_IN", "OVERSTAY");
        LeaveReason leaveReason = stays.leaveReason(b, stays.today(), in.leaveReason());
        List<InspectionService.Item> items = inspections.items(b.bedSpaceId(), in.record());
        BigDecimal own = DamageChargeService.own(b, charges.draft(b, items));
        return stays.plan(b, basis(items, own, in.damageAmount(), in.damageReason(), in.note(), leaveReason),
                        stays.today(), false)
                .settlement();
    }

    /**
     * BA 9.3: a staff check-out of a CHECKED_IN booking records and reviews in one step, then waits for the student
     * like any other; an ASSIGNED booking of a RESERVED/DROPPED student still leaves at once (v1).
     */
    @Transactional
    public StayService.Settlement staffCheckOut(long bookingId, StayService.CheckOutInput in) {
        StayService.Locked b = stays.lock(bookingId);
        boolean overstay = b.status().equals("OVERSTAY");
        if (!b.status().equals("CHECKED_IN") && !overstay) {
            return stays.checkOut(bookingId, in);
        }
        LeaveReason leaveReason = stays.leaveReason(b, stays.today(), in.leaveReason());
        String why = in.note() == null ? "" : in.note().trim();
        if (overstay) {
            // Slice 14 spec 5.2: the student is not there to agree, so staff leave a photo and a reason.
            if (in.photoIds() == null || in.photoIds().isEmpty()) {
                throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "PHOTO_REQUIRED",
                        "Trả phòng hộ đơn quá hạn phải có ít nhất một ảnh hiện trạng");
            }
            if (why.length() < OVERSTAY_REASON_MIN) {
                throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "REASON_TOO_SHORT",
                        "Lý do trả phòng hộ đơn quá hạn cần ít nhất " + OVERSTAY_REASON_MIN + " ký tự",
                        Map.of("min", OVERSTAY_REASON_MIN));
            }
        }
        InspectionService.RecordInput record = new InspectionService.RecordInput(
                in.items() == null ? List.of() : in.items(), in.photoIds(), in.note());
        List<InspectionService.Item> items = inspections.items(b.bedSpaceId(), record);
        inspections.closeDueCheckIn(bookingId);
        LocalDate today = stays.today();
        List<DamageChargeService.ChargeDraft> written = charges.create(b, charges.draft(b, items));
        StayService.Settlement statement = withStatus(stays.plan(b, basis(items, charges.ownDamage(bookingId),
                in.damageAmount(), in.damageReason(), in.note(), leaveReason), today, false).settlement(), "CHECKOUT_REVIEW");
        inspections.insert(bookingId, "CHECK_OUT", items, record);
        jdbc.sql("UPDATE bookings SET check_out_date = ? WHERE id = ?").params(today, bookingId).update();
        Instant due = sendStatement(b, items, new String[0], Map.of(), in.damageAmount(), in.damageReason(), in.note(), statement);
        tasks.closeOverstay(bookingId);
        tasks.openDoorCode(roomOf(b), bookingId);
        audit.record(overstay ? "STAFF_CHECKOUT_OVERSTAY" : "STAFF_CHECKOUT", AuditTarget.booking(bookingId),
                Map.of("status", b.status()), leave(statement, Map.of("status", "CHECKOUT_REVIEW", "roomRefundAmount", statement.roomRefundAmount())),
                overstay ? why : null);
        charges.announce(b, written, due);
        return statement;
    }

    /**
     * Spec 6.4: settles a CHECKOUT_REVIEW booking once ({@code trigger} STUDENT_ACCEPT, TIMEOUT or, slice 14,
     * DISPUTE_DECIDED), recomputed now; any number that moved since the statement is named in the settlement note. A
     * second call answers 409; so does anything but the manager's decision while a dispute is open (plan ruling 3).
     */
    @Transactional
    public StayService.Settlement finalizeSettlement(long bookingId, String trigger) {
        return finalizeSettlement(bookingId, trigger, null);
    }

    /** {@code seen}: the reviewed_at of the statement the student accepted; null skips the check (app 1.2.1, lỗi 58). */
    @Transactional
    public StayService.Settlement finalizeSettlement(long bookingId, String trigger, Instant seen) {
        StayService.Locked b = stays.lock(bookingId);
        StayService.requireStatus(b, "CHECKOUT_REVIEW");
        Row r = row(bookingId).orElseThrow();
        // milliseconds: a client may hold the time in a type without microseconds (JS Date)
        if (seen != null && !seen.truncatedTo(ChronoUnit.MILLIS).equals(r.version().truncatedTo(ChronoUnit.MILLIS))) {
            throw new BusinessException(HttpStatus.CONFLICT, "STATEMENT_CHANGED",
                    "Bảng kê vừa thay đổi. Mở lại để xem số mới trước khi đồng ý");
        }
        if (r.disputedAt() != null && !trigger.equals("DISPUTE_DECIDED")) {
            throw new BusinessException(HttpStatus.CONFLICT, "DISPUTE_OPEN",
                    "Bảng kê đang được khiếu nại, chờ quản lý quyết định");
        }
        StayService.Settlement sent = json.readValue(r.statement(), StayService.Settlement.class);
        StayService.SettlementPlan p = stays.plan(b, basis(r, r.legacyDamage() ? null : charges.ownDamage(bookingId)),
                leaveDate(bookingId), true);
        String changes = changes(sent, p.settlement());
        if (!changes.isEmpty()) {
            String why = "Bảng kê thay đổi so với bản đã gửi: " + changes + " (tính lại lúc quyết toán)";
            p = new StayService.SettlementPlan(p.booking(), p.leaveDate(), p.settlement(), p.offsets(),
                    p.note().isEmpty() ? why : p.note() + ". " + why);
        }
        StayService.Settlement done = stays.apply(p, "CHECKED_OUT");
        charges.issue(b, done.damageInvoiceId());
        jdbc.sql("UPDATE checkout_reviews SET final_statement = CAST(? AS jsonb) WHERE booking_id = ?")
                .params(json.writeValueAsString(done), bookingId).update();
        notifications.notify(b.studentId(), "Đã quyết toán trả phòng",
                "Hoàn tiền phòng " + vnd(done.roomRefundAmount()) + " ₫."
                        + (done.damageInvoiceAmount().signum() > 0
                        ? " Hóa đơn bồi thường " + vnd(done.damageInvoiceAmount()) + " ₫." : "")
                        + (done.overstayInvoice().signum() > 0
                        ? " Hóa đơn tiền ở quá hạn " + vnd(done.overstayInvoice()) + " ₫." : "")
                        + (done.roomRefundAmount().signum() > 0 && !hasRefundAccount(b.studentId())
                        ? " Chưa có số tài khoản nhận tiền hoàn: hãy nhập trong mục Hoàn tiền để quản lý KTX chuyển." : ""));
        audit.record("SETTLEMENT", AuditTarget.booking(bookingId), Map.of("status", "CHECKOUT_REVIEW"), done, trigger);
        return done;
    }

    /**
     * Slice 14 spec 3.5: the manager changed the charges; the statement is recomputed and sent again with a fresh
     * deadline. The clerk's hand-set damage is dropped only when the leaver's own share changed (plan ruling 4).
     * The caller holds the booking lock.
     */
    void resend(StayService.Locked b, String why, boolean leaverShareChanged) {
        if (leaverShareChanged) {
            clearHandSetDamage(b.id());
        }
        Row r = row(b.id()).orElseThrow();
        StayService.Settlement statement = withStatus(stays.plan(b, basis(r, charges.ownDamage(b.id())), leaveDate(b.id()), false)
                .settlement(), "CHECKOUT_REVIEW");
        Instant due = clock.instant().plus(Duration.ofHours(settings.getInt(SettingKey.DISPUTE_HOURS)));
        // resent_at is the statement version the student accepts against; reviewed_at stays the clerk's (BA 14/12/2026)
        jdbc.sql("UPDATE checkout_reviews SET statement = CAST(? AS jsonb), resent_at = ? WHERE booking_id = ?")
                .params(json.writeValueAsString(statement), Timestamp.from(clock.instant()), b.id()).update();
        jdbc.sql("UPDATE bookings SET review_due_at = ? WHERE id = ?").params(Timestamp.from(due), b.id()).update();
        notifications.notify(b.studentId(), "Bảng kê trả phòng đã cập nhật", why + ". Dự kiến hoàn tiền phòng "
                + vnd(statement.roomRefundAmount())
                + " ₫. Hãy xem và đồng ý trước " + WHEN.format(due) + "; quá hạn hệ thống tự quyết toán.");
    }

    /** The manager now set the leaver's share, so the clerk's hand-set damage no longer holds (plan ruling 4). */
    void clearHandSetDamage(long bookingId) {
        jdbc.sql("UPDATE checkout_reviews SET damage_amount = NULL, damage_reason = NULL WHERE booking_id = ?")
                .param(bookingId).update();
    }

    /** What the student sees (spec 6.4); 409 before the clerk sent a statement. */
    @Transactional(readOnly = true)
    public StudentSettlement forStudent(long bookingId) {
        Row r = row(bookingId).orElseThrow(() -> new BusinessException(HttpStatus.CONFLICT, "INVALID_STATE",
                "Nhân viên chưa kiểm tra phòng, chưa có bảng kê"));
        return new StudentSettlement(stays.get(bookingId).status(), json.readValue(r.statement(), StayService.Settlement.class),
                r.dueAt(), r.finalStatement() == null ? null : json.readValue(r.finalStatement(), StayService.Settlement.class),
                r.disputedAt(), List.of(json.readValue(r.items(), InspectionService.Item[].class)), Arrays.asList(r.photos()),
                jdbc.sql("SELECT item_code FROM damage_charges WHERE booking_id = ? AND status = 'WAIVED' ORDER BY id")
                        .param(bookingId).query(String.class).list(),
                r.version(), r.damageAmount() == null ? null : r.damageReason());
    }

    // ---------------------------------------------------------------- helpers

    private boolean hasRefundAccount(long studentId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM refund_accounts WHERE student_id = ?)").param(studentId)
                .query(Boolean.class).single();
    }

    private Instant sendStatement(StayService.Locked b, List<InspectionService.Item> items, String[] photos,
                                  Map<String, List<UUID>> itemPhotos,
                                  BigDecimal damageAmount, String damageReason, String note, StayService.Settlement statement) {
        Instant now = clock.instant();
        Instant due = now.plus(Duration.ofHours(settings.getInt(SettingKey.DISPUTE_HOURS)));
        jdbc.sql("""
                        INSERT INTO checkout_reviews (booking_id, items, photo_paths, item_photos, damage_amount, damage_reason, note,
                            statement, reviewed_by, reviewed_at, leave_reason)
                        VALUES (?, CAST(? AS jsonb), CAST(? AS text[]), CAST(? AS jsonb), ?, ?, ?, CAST(? AS jsonb), ?, ?, ?)""")
                .params(b.id(), json.writeValueAsString(items), photos, json.writeValueAsString(itemPhotos), damageAmount, blankToNull(damageReason),
                        blankToNull(note), json.writeValueAsString(statement), CurrentUser.id(), Timestamp.from(now), statement.leaveReason())
                .update();
        jdbc.sql("UPDATE bookings SET status = 'CHECKOUT_REVIEW', review_due_at = ? WHERE id = ?")
                .params(Timestamp.from(due), b.id()).update();
        notifications.notify(b.studentId(), "Bảng kê trả phòng đã sẵn sàng",
                "Dự kiến hoàn tiền phòng "
                        + vnd(statement.roomRefundAmount()) + " ₫. Hãy xem và đồng ý trước " + WHEN.format(due)
                        + "; quá hạn hệ thống tự quyết toán.");
        return due;
    }

    /** The clerk's full item list; an item they turned DAMAGED/MISSING against the student's record needs its own photo. */
    private List<InspectionService.Item> reviewItems(StayService.Locked b, ReviewInput in) {
        List<InspectionService.Item> items = inspections.items(b.bedSpaceId(), new InspectionService.RecordInput(in.items(), in.photoIds(), in.note()));
        Map<String, InspectionService.Condition> student = inspections.forBooking(b.id()).stream()
                .filter(r -> r.kind().equals("CHECK_OUT")).reduce((x, y) -> y).map(r -> r.items().stream()
                        .collect(Collectors.toMap(InspectionService.Item::code, InspectionService.Item::condition)))
                .orElse(Map.of());
        for (InspectionService.Item i : items) {
            if (i.condition() != InspectionService.Condition.OK && i.condition() != student.get(i.code())
                    && in.photosOf(i.code()).isEmpty()) {
                throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "PHOTO_REQUIRED",
                        "Mục hỏng hoặc mất nhân viên thêm phải có ảnh", Map.of("code", i.code()));
            }
        }
        return items;
    }

    private static StayService.CheckoutBasis basis(List<InspectionService.Item> items, BigDecimal own, BigDecimal damage, String reason,
                                                   String note, LeaveReason leaveReason) {
        return new StayService.CheckoutBasis(items, own, damage, reason, note, null, leaveReason);
    }

    /** A sent statement recomputed: its items and the clerk's and manager's amounts. */
    private StayService.CheckoutBasis basis(Row r, BigDecimal own) {
        return new StayService.CheckoutBasis(List.of(json.readValue(r.items(), InspectionService.Item[].class)), own,
                r.damageAmount(), r.damageReason(), r.note(), r.overstayOverride(),
                r.leaveReason() == null ? null : LeaveReason.valueOf(r.leaveReason()));
    }

    private LocalDate leaveDate(long bookingId) {
        return jdbc.sql("SELECT check_out_date FROM bookings WHERE id = ?").param(bookingId).query(LocalDate.class).single();
    }

    private long roomOf(StayService.Locked b) {
        return jdbc.sql("SELECT room_id FROM bed_spaces WHERE id = ?").param(b.bedSpaceId()).query(Long.class).single();
    }

    private Optional<Row> row(long bookingId) {
        return jdbc.sql("""
                        SELECT r.items::text, r.photo_paths, r.damage_amount, r.damage_reason, r.note, r.statement::text,
                               r.final_statement::text, r.reviewed_at, b.review_due_at, r.legacy_damage, r.disputed_at,
                               r.overstay_override, r.leave_reason, r.resent_at, r.item_photos::text
                        FROM checkout_reviews r JOIN bookings b ON b.id = r.booking_id WHERE r.booking_id = ?""")
                .param(bookingId).query((rs, i) -> new Row(rs.getString(1), strings(rs.getArray(2)), rs.getBigDecimal(3),
                        rs.getString(4), rs.getString(5), rs.getString(6), rs.getString(7), rs.getTimestamp(8).toInstant(),
                        instant(rs.getTimestamp(9)), rs.getBoolean(10), instant(rs.getTimestamp(11)), rs.getBigDecimal(12),
                        rs.getString(13), instant(rs.getTimestamp(14)), rs.getString(15)))
                .optional();
    }

    private ReviewView view(Row r) {
        return new ReviewView(List.of(json.readValue(r.items(), InspectionService.Item[].class)), Arrays.asList(r.photos()),
                r.damageAmount(), r.damageReason(), json.readValue(r.statement(), StayService.Settlement.class), r.dueAt(),
                r.reviewedAt(), json.readValue(r.itemPhotos(), new TypeReference<Map<String, List<String>>>() {}));
    }

    private static Instant instant(Timestamp t) {
        return t == null ? null : t.toInstant();
    }

    private static String[] strings(Array a) throws SQLException {
        return a == null ? new String[0] : (String[]) a.getArray();
    }

    /** "hoàn cọc 200.000 → 120.000, ..." for every amount that moved. */
    static String changes(StayService.Settlement sent, StayService.Settlement now) {
        List<String> out = new ArrayList<>();
        diff(out, "hư hỏng", sent.damageAmount(), now.damageAmount());
        diff(out, "tiền quá hạn", sent.overstay(), now.overstay());
        diff(out, "nợ điện nước/chênh lệch", sent.unpaidUtilityAmount(), now.unpaidUtilityAmount());
        diff(out, "hoàn tiền phòng", sent.roomRefundAmount(), now.roomRefundAmount());
        diff(out, "hoàn cọc", sent.refundAmount(), now.refundAmount());
        diff(out, "hóa đơn bồi thường", sent.damageInvoiceAmount(), now.damageInvoiceAmount());
        diff(out, "hóa đơn quá hạn", sent.overstayInvoice(), now.overstayInvoice());
        return String.join(", ", out);
    }

    private static void diff(List<String> out, String label, BigDecimal before, BigDecimal after) {
        if (before.compareTo(after) != 0) {
            out.add(label + " " + vnd(before) + " → " + vnd(after));
        }
    }

    public static String vnd(BigDecimal amount) {
        return NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN")).format(amount);
    }

    private static StayService.Settlement withStatus(StayService.Settlement s, String status) {
        return new StayService.Settlement(s.bookingId(), status, s.depositAmount(), s.defaultDamage(), s.damageAmount(),
                s.unpaidUtilityAmount(), s.roomRefundAmount(), s.refundAmount(), s.damageInvoiceAmount(),
                s.damageInvoiceId(), s.continuing(), s.changedItems(), s.overstayDays(), s.overstayAmount(),
                s.overstayInvoiceAmount(), s.overstayInvoiceId(), s.leaveReason());
    }

    /** Lát 23: the audit of a sent statement names the leave reason and its percent. */
    private Map<String, Object> leave(StayService.Settlement s, Map<String, Object> base) {
        Map<String, Object> out = new LinkedHashMap<>(base);
        if (s.leaveReason() != null) {
            out.put("leaveReason", s.leaveReason());
            out.put("leavePercent", settings.getInt(LeaveReason.valueOf(s.leaveReason()).percentKey()));
        }
        return out;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
