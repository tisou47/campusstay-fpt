package vn.edu.fpt.campusstay.utility;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.common.ClockConfig;
import vn.edu.fpt.campusstay.payment.InvoiceService;
import vn.edu.fpt.campusstay.selfservice.CheckoutReviewService;
import vn.edu.fpt.campusstay.selfservice.NotificationService;
import vn.edu.fpt.campusstay.settings.SettingKey;
import vn.edu.fpt.campusstay.settings.SettingsService;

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

/** Preview and issue of a utility period (spec slice 8 §5). */
@Service
public class UtilityService {

    public record RoomResultView(long roomId, String buildingCode, String roomNumber, int days, long totalNights,
                                 BigDecimal elecUsed, BigDecimal waterUsed, BigDecimal elecQuota, BigDecimal waterQuota,
                                 BigDecimal elecExcess, BigDecimal waterExcess, BigDecimal elecPrice,
                                 BigDecimal waterPrice, BigDecimal elecAmount, BigDecimal waterAmount, BigDecimal total) {}

    public record ShareView(long bookingId, long studentId, String studentCode, String fullName, long nights,
                            BigDecimal amount, Long invoiceId) {}

    private static final DateTimeFormatter DUE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final JdbcClient jdbc;
    private final JdbcTemplate batch;
    private final Clock clock;
    private final SettingsService settings;
    private final UtilityPeriodService periods;
    private final UtilityLoader loader;
    private final InvoiceService invoices;
    private final UtilityMailer mailer;
    private final NotificationService notifications;

    public UtilityService(JdbcClient jdbc, JdbcTemplate batch, Clock clock, SettingsService settings,
                          UtilityPeriodService periods, UtilityLoader loader, InvoiceService invoices,
                          UtilityMailer mailer, NotificationService notifications) {
        this.invoices = invoices;
        this.mailer = mailer;
        this.notifications = notifications;
        this.jdbc = jdbc;
        this.batch = batch;
        this.clock = clock;
        this.settings = settings;
        this.periods = periods;
        this.loader = loader;
    }

    /** Runs the split at today's prices and replaces the previous preview. */
    @Transactional
    public UtilityPeriodService.PeriodView preview(long periodId) {
        UtilityPeriodService.Period p = periods.lock(periodId, true);
        notIssued(p);
        UtilityLoader.Inputs in = inputs(p);
        jdbc.sql("DELETE FROM utility_shares WHERE period_id = ?").param(p.id()).update();
        jdbc.sql("DELETE FROM utility_room_results WHERE period_id = ?").param(p.id()).update();
        List<Object[]> results = new ArrayList<>();
        List<Object[]> shares = new ArrayList<>();
        for (Map.Entry<Long, UtilitySplit.Room> e : in.rooms().entrySet()) {
            UtilitySplit.Room room = e.getValue();
            UtilitySplit.Result r = UtilitySplit.split(room, UtilitySplit.Mode.NIGHTS);
            results.add(new Object[]{p.id(), e.getKey(), p.yearMonth().lengthOfMonth(), r.totalNights(), room.elecUsed(), room.waterUsed(),
                    room.elecQuota(), room.waterQuota(), r.elecExcess(), r.waterExcess(), room.elecPrice(), room.waterPrice(),
                    r.elecAmount(), r.waterAmount(), r.total()});
            for (UtilitySplit.Share s : r.shares()) {
                shares.add(new Object[]{p.id(), e.getKey(), s.bookingId(), s.studentId(), s.nights(), s.amount()});
            }
        }
        batch.batchUpdate("""
                INSERT INTO utility_room_results (period_id, room_id, days, total_nights, elec_used, water_used, elec_quota,
                    water_quota, elec_excess, water_excess, elec_price, water_price, elec_amount, water_amount, total)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""", results);
        batch.batchUpdate("""
                INSERT INTO utility_shares (period_id, room_id, booking_id, student_id, nights, amount)
                VALUES (?, ?, ?, ?, ?, ?)""", shares);
        jdbc.sql("UPDATE utility_periods SET status = 'PREVIEWED', preview_hash = ?, previewed_at = ? WHERE id = ?")
                .params(in.hash(), Timestamp.from(clock.instant()), p.id()).update();
        return periods.view(p.id());
    }

    /**
     * One UTILITY invoice per student with something to pay, one line per room; prices snapshotted on the period.
     * Refused when anything the preview read has changed since (ruling 10). Mails go out after the commit.
     */
    @Transactional
    public UtilityPeriodService.PeriodView issue(long periodId) {
        UtilityPeriodService.Period p = periods.lock(periodId, true);
        notIssued(p);
        if (!p.status().equals("PREVIEWED")) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "PREVIEW_REQUIRED",
                    "Hãy xem trước bảng chia trước khi phát hành");
        }
        BigDecimal elecPrice = settings.getMoney(SettingKey.ELEC_PRICE_PER_KWH);
        BigDecimal waterPrice = settings.getMoney(SettingKey.WATER_PRICE_PER_M3);
        UtilityLoader.Inputs in = inputs(p);
        if (!in.hash().equals(p.previewHash())) {
            throw new BusinessException(HttpStatus.CONFLICT, "STALE_PREVIEW",
                    "Chỉ số, booking hoặc đơn giá đã thay đổi kể từ lúc xem trước, hãy xem trước lại");
        }
        record Part(long studentId, String email, String fullName, String room, long nights, long roomNights,
                    BigDecimal amount, long latestBooking) {}
        List<Part> parts = jdbc.sql("""
                        SELECT sh.student_id, s.email, s.full_name, bu.code || '-' || r.room_number AS room,
                               sum(sh.nights) AS nights, rr.total_nights AS room_nights, sum(sh.amount) AS amount,
                               max(sh.booking_id) AS latest_booking
                        FROM utility_shares sh JOIN students s ON s.id = sh.student_id
                        JOIN utility_room_results rr ON rr.period_id = sh.period_id AND rr.room_id = sh.room_id
                        JOIN rooms r ON r.id = sh.room_id JOIN buildings bu ON bu.id = r.building_id
                        WHERE sh.period_id = ?
                        GROUP BY sh.student_id, s.id, rr.period_id, rr.room_id, r.id, bu.id
                        ORDER BY sh.student_id, bu.code, r.floor, r.room_number""")
                .param(p.id()).query(Part.class).list();
        String month = p.yearMonth().format(UtilityPeriodService.MONTH);
        Long monthTerm = jdbc.sql("""
                        SELECT id FROM academic_terms WHERE start_date <= :d AND end_date >= :d ORDER BY start_date LIMIT 1""")
                .param("d", p.yearMonth().atEndOfMonth()).query(Long.class).optional().orElse(null);
        Instant now = clock.instant();
        Instant due = now.plus(Duration.ofDays(settings.getInt(SettingKey.UTILITY_DUE_DAYS)));
        List<UtilityMailer.Notice> notices = new ArrayList<>();
        Map<Long, List<Part>> byStudent = new LinkedHashMap<>();
        parts.forEach(x -> byStudent.computeIfAbsent(x.studentId(), k -> new ArrayList<>()).add(x));
        for (List<Part> mine : byStudent.values()) {
            List<InvoiceService.Line> lines = mine.stream().filter(x -> x.amount().signum() > 0)
                    .map(x -> new InvoiceService.Line("UTILITY", "Điện nước tháng " + month + " — phòng " + x.room()
                            + " (" + x.nights() + "/" + x.roomNights() + " đêm)", x.amount()))
                    .toList();
            if (lines.isEmpty()) {
                continue;
            }
            Part first = mine.getFirst();
            long latest = mine.stream().mapToLong(Part::latestBooking).max().orElseThrow();
            long termId = monthTerm != null ? monthTerm
                    : in.stayTerms().getOrDefault(latest, jdbc.sql("SELECT term_id FROM bookings WHERE id = ?")
                            .param(latest).query(Long.class).single());
            long invoiceId = invoices.createUtility(first.studentId(), termId, p.id(), lines, due);
            jdbc.sql("UPDATE utility_shares SET invoice_id = ? WHERE period_id = ? AND student_id = ?")
                    .params(invoiceId, p.id(), first.studentId()).update();
            BigDecimal total = lines.stream().map(InvoiceService.Line::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
            String code = jdbc.sql("SELECT code FROM invoices WHERE id = ?").param(invoiceId).query(String.class).single();
            LocalDate dueOn = LocalDate.ofInstant(due, ClockConfig.ZONE);
            notices.add(new UtilityMailer.Notice(first.email(), first.fullName(), month, code, total, dueOn));
            notifications.inApp(first.studentId(), "Hóa đơn điện nước tháng " + month, "Số tiền "
                    + CheckoutReviewService.vnd(total) + " ₫. Hạn thanh toán " + dueOn.format(DUE) + ".");
        }
        jdbc.sql("""
                        UPDATE utility_periods SET status = 'ISSUED', elec_price = ?, water_price = ?, issued_at = ?,
                            issued_by = ? WHERE id = ?""")
                .params(elecPrice, waterPrice, Timestamp.from(now), CurrentUser.id(), p.id()).update();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                notices.forEach(mailer::send);
            }
        });
        return periods.view(p.id());
    }

    @Transactional(readOnly = true)
    public List<RoomResultView> rooms(long periodId) {
        periods.find(periodId);
        return jdbc.sql("""
                        SELECT rr.room_id, bu.code AS building_code, r.room_number, rr.days, rr.total_nights, rr.elec_used,
                               rr.water_used, rr.elec_quota, rr.water_quota, rr.elec_excess, rr.water_excess, rr.elec_price,
                               rr.water_price, rr.elec_amount, rr.water_amount, rr.total
                        FROM utility_room_results rr JOIN rooms r ON r.id = rr.room_id
                        JOIN buildings bu ON bu.id = r.building_id
                        WHERE rr.period_id = ? ORDER BY bu.code, r.floor, r.room_number""")
                .param(periodId).query(RoomResultView.class).list();
    }

    @Transactional(readOnly = true)
    public List<ShareView> shares(long periodId, long roomId) {
        periods.find(periodId);
        return jdbc.sql("""
                        SELECT sh.booking_id, sh.student_id, s.student_code, s.full_name, sh.nights, sh.amount, sh.invoice_id
                        FROM utility_shares sh JOIN students s ON s.id = sh.student_id
                        WHERE sh.period_id = ? AND sh.room_id = ? ORDER BY sh.booking_id""")
                .params(periodId, roomId).query(ShareView.class).list();
    }

    // ---------------------------------------------------------------- shared

    private UtilityLoader.Inputs inputs(UtilityPeriodService.Period p) {
        UtilityLoader.Inputs in = loader.load(p, settings.getMoney(SettingKey.ELEC_PRICE_PER_KWH),
                settings.getMoney(SettingKey.WATER_PRICE_PER_M3));
        if (!in.missing().isEmpty()) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "MISSING_READINGS",
                    "Còn " + in.missing().size() + " phòng có người ở chưa nhập chỉ số", Map.of("rooms", in.missing()));
        }
        return in;
    }

    private static void notIssued(UtilityPeriodService.Period p) {
        if (p.status().equals("ISSUED")) {
            throw new BusinessException(HttpStatus.CONFLICT, "ALREADY_ISSUED", "Kỳ chốt này đã phát hành");
        }
    }
}
