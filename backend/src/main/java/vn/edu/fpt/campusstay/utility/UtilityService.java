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
import java.util.stream.Collectors;

/** Preview and issue of a term's utility run (lát 24 spec §5). */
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
    private final UtilityRunService runs;
    private final UtilityLoader loader;
    private final InvoiceService invoices;
    private final UtilityMailer mailer;
    private final NotificationService notifications;

    public UtilityService(JdbcClient jdbc, JdbcTemplate batch, Clock clock, SettingsService settings,
                          UtilityRunService runs, UtilityLoader loader, InvoiceService invoices,
                          UtilityMailer mailer, NotificationService notifications) {
        this.invoices = invoices;
        this.mailer = mailer;
        this.notifications = notifications;
        this.jdbc = jdbc;
        this.batch = batch;
        this.clock = clock;
        this.settings = settings;
        this.runs = runs;
        this.loader = loader;
    }

    /** Runs the split at today's prices, quotas and split mode, and replaces the previous preview. */
    @Transactional
    public UtilityRunService.RunView preview(long runId) {
        UtilityRunService.Run run = runs.lock(runId);
        notIssued(run);
        UtilitySplit.Mode mode = mode();
        UtilityLoader.Inputs in = inputs(run, mode);
        jdbc.sql("DELETE FROM utility_shares WHERE run_id = ?").param(run.id()).update();
        jdbc.sql("DELETE FROM utility_room_results WHERE run_id = ?").param(run.id()).update();
        List<Object[]> results = new ArrayList<>();
        List<Object[]> shares = new ArrayList<>();
        for (Map.Entry<Long, UtilitySplit.Room> e : in.rooms().entrySet()) {
            UtilitySplit.Room room = e.getValue();
            UtilitySplit.Result r = UtilitySplit.split(room, mode);
            results.add(new Object[]{run.id(), e.getKey(), in.days(), r.totalNights(), room.elecUsed(), room.waterUsed(),
                    room.elecQuota(), room.waterQuota(), r.elecExcess(), r.waterExcess(), room.elecPrice(), room.waterPrice(),
                    r.elecAmount(), r.waterAmount(), r.total()});
            for (UtilitySplit.Share s : r.shares()) {
                shares.add(new Object[]{run.id(), e.getKey(), s.bookingId(), s.studentId(), s.nights(), s.amount()});
            }
        }
        batch.batchUpdate("""
                INSERT INTO utility_room_results (run_id, room_id, days, total_nights, elec_used, water_used, elec_quota,
                    water_quota, elec_excess, water_excess, elec_price, water_price, elec_amount, water_amount, total)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""", results);
        batch.batchUpdate("""
                INSERT INTO utility_shares (run_id, room_id, booking_id, student_id, nights, amount)
                VALUES (?, ?, ?, ?, ?, ?)""", shares);
        jdbc.sql("""
                        UPDATE utility_runs SET status = 'PREVIEWED', split_mode = ?, preview_hash = ?, previewed_at = ?
                        WHERE id = ?""")
                .params(mode.name(), in.hash(), Timestamp.from(clock.instant()), run.id()).update();
        return runs.view(run.id());
    }

    /**
     * One UTILITY invoice per student with something to pay, one line per room; prices snapshotted on the run.
     * Refused when anything the preview read has changed since (spec §5.4). Mails go out after the commit.
     */
    @Transactional
    public UtilityRunService.RunView issue(long runId) {
        UtilityRunService.Run run = runs.lock(runId);
        notIssued(run);
        if (!run.status().equals("PREVIEWED")) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "PREVIEW_REQUIRED",
                    "Hãy xem trước bảng chia trước khi phát hành");
        }
        BigDecimal elecPrice = settings.getMoney(SettingKey.ELEC_PRICE_PER_KWH);
        BigDecimal waterPrice = settings.getMoney(SettingKey.WATER_PRICE_PER_M3);
        UtilityLoader.Inputs in = inputs(run, mode());
        if (!in.hash().equals(run.previewHash())) {
            throw new BusinessException(HttpStatus.CONFLICT, "STALE_PREVIEW",
                    "Chỉ số, đơn ở, đơn giá, định mức hoặc cách chia đã thay đổi kể từ lúc xem trước, hãy xem trước lại");
        }
        record Part(long studentId, String email, String fullName, String room, long nights, long roomNights,
                    long roomPeople, BigDecimal amount) {}
        List<Part> parts = jdbc.sql("""
                        SELECT sh.student_id, s.email, s.full_name, bu.code || '-' || r.room_number AS room,
                               sum(sh.nights) AS nights, rr.total_nights AS room_nights,
                               (SELECT count(DISTINCT x.student_id) FROM utility_shares x
                                WHERE x.run_id = rr.run_id AND x.room_id = rr.room_id) AS room_people,
                               sum(sh.amount) AS amount
                        FROM utility_shares sh JOIN students s ON s.id = sh.student_id
                        JOIN utility_room_results rr ON rr.run_id = sh.run_id AND rr.room_id = sh.room_id
                        JOIN rooms r ON r.id = sh.room_id JOIN buildings bu ON bu.id = r.building_id
                        WHERE sh.run_id = ?
                        GROUP BY sh.student_id, s.id, rr.id, r.id, bu.id
                        ORDER BY sh.student_id, bu.code, r.floor, length(r.room_number), r.room_number""")
                .param(run.id()).query(Part.class).list();
        Instant now = clock.instant();
        Instant due = now.plus(Duration.ofDays(settings.getInt(SettingKey.UTILITY_DUE_DAYS)));
        LocalDate dueOn = LocalDate.ofInstant(due, ClockConfig.ZONE);
        List<UtilityMailer.Notice> notices = new ArrayList<>();
        boolean equal = jdbc.sql("SELECT split_mode FROM utility_runs WHERE id = ?").param(run.id()).query(String.class)
                .single().equals(UtilitySplit.Mode.EQUAL.name());
        Map<Long, List<Part>> byStudent = parts.stream()
                .collect(Collectors.groupingBy(Part::studentId, LinkedHashMap::new, Collectors.toList()));
        for (List<Part> mine : byStudent.values()) {
            List<InvoiceService.Line> lines = mine.stream().filter(x -> x.amount().signum() > 0)
                    .map(x -> new InvoiceService.Line("UTILITY", "Điện nước kỳ " + run.termName() + " — phòng " + x.room()
                            + (equal ? " (chia đều " + x.roomPeople() + " người)" : " (" + x.nights() + "/" + x.roomNights() + " đêm)"),
                            x.amount()))
                    .toList();
            if (lines.isEmpty()) {
                continue;
            }
            Part first = mine.getFirst();
            long invoiceId = invoices.createUtility(first.studentId(), run.termId(), run.id(), lines, due);
            jdbc.sql("UPDATE utility_shares SET invoice_id = ? WHERE run_id = ? AND student_id = ?")
                    .params(invoiceId, run.id(), first.studentId()).update();
            BigDecimal total = lines.stream().map(InvoiceService.Line::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
            String code = jdbc.sql("SELECT code FROM invoices WHERE id = ?").param(invoiceId).query(String.class).single();
            notices.add(new UtilityMailer.Notice(first.email(), first.fullName(), run.termName(), code, total, dueOn));
            notifications.inApp(first.studentId(), "Hóa đơn điện nước kỳ " + run.termName(), "Số tiền "
                    + CheckoutReviewService.vnd(total) + " ₫. Hạn thanh toán " + dueOn.format(DUE) + ".");
        }
        jdbc.sql("""
                        UPDATE utility_runs SET status = 'ISSUED', elec_price = ?, water_price = ?, issued_at = ?,
                            issued_by = ? WHERE id = ?""")
                .params(elecPrice, waterPrice, Timestamp.from(now), CurrentUser.id(), run.id()).update();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                notices.forEach(mailer::send);
            }
        });
        return runs.view(run.id());
    }

    @Transactional(readOnly = true)
    public List<RoomResultView> rooms(long runId) {
        runs.find(runId);
        return jdbc.sql("""
                        SELECT rr.room_id, bu.code AS building_code, r.room_number, rr.days, rr.total_nights, rr.elec_used,
                               rr.water_used, rr.elec_quota, rr.water_quota, rr.elec_excess, rr.water_excess, rr.elec_price,
                               rr.water_price, rr.elec_amount, rr.water_amount, rr.total
                        FROM utility_room_results rr JOIN rooms r ON r.id = rr.room_id
                        JOIN buildings bu ON bu.id = r.building_id
                        WHERE rr.run_id = ? ORDER BY bu.code, r.floor, length(r.room_number), r.room_number""")
                .param(runId).query(RoomResultView.class).list();
    }

    @Transactional(readOnly = true)
    public List<ShareView> shares(long runId, long roomId) {
        runs.find(runId);
        return jdbc.sql("""
                        SELECT sh.booking_id, sh.student_id, s.student_code, s.full_name, sh.nights, sh.amount, sh.invoice_id
                        FROM utility_shares sh JOIN students s ON s.id = sh.student_id
                        WHERE sh.run_id = ? AND sh.room_id = ? ORDER BY sh.booking_id""")
                .params(runId, roomId).query(ShareView.class).list();
    }

    // ---------------------------------------------------------------- shared

    private UtilitySplit.Mode mode() {
        return UtilitySplit.Mode.valueOf(settings.getString(SettingKey.UTILITY_SPLIT_MODE));
    }

    private UtilityLoader.Inputs inputs(UtilityRunService.Run run, UtilitySplit.Mode mode) {
        UtilityLoader.Inputs in = loader.load(run, settings.getMoney(SettingKey.ELEC_PRICE_PER_KWH),
                settings.getMoney(SettingKey.WATER_PRICE_PER_M3), mode);
        if (!in.missing().isEmpty()) {
            String list = in.missing().stream().map(m -> m.buildingCode() + "-" + m.roomNumber() + " tháng "
                    + java.time.YearMonth.from(m.month()).format(UtilityPeriodService.MONTH)).collect(Collectors.joining(", "));
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "MISSING_READINGS",
                    "Chưa nhập chỉ số: " + list, Map.of("rooms", in.missing()));
        }
        return in;
    }

    private static void notIssued(UtilityRunService.Run run) {
        if (run.status().equals("ISSUED")) {
            throw new BusinessException(HttpStatus.CONFLICT, "ALREADY_ISSUED", "Đợt tính điện nước này đã phát hành");
        }
    }
}
