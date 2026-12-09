package vn.edu.fpt.campusstay.operations;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.common.ClockConfig;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.settings.SettingKey;
import vn.edu.fpt.campusstay.settings.SettingsService;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

/**
 * A student's stay on a bed (spec slice 7 §4, §8): check-in, check-out, transfer. Every write locks the booking row
 * first ({@code FOR UPDATE}), so two clerks acting on one booking run one after the other.
 */
@Service
public class StayService {

    public record BookingView(long id, long studentId, String studentCode, String fullName, Gender gender,
                              String academicStatus, long termId, String termName, String termStatus, LocalDate startDate,
                              LocalDate endDate, String status, LocalDate checkInDate, LocalDate checkOutDate,
                              long bedSpaceId, String buildingCode, String roomNumber, String bedLabel, long roomTypeId,
                              String roomTypeName, Long previousBookingId, String note) {}

    static final String BOOKING_SELECT = """
            SELECT bk.id, bk.student_id, s.student_code, s.full_name, s.gender, s.academic_status, bk.term_id,
                   t.name AS term_name, t.status AS term_status, t.start_date, t.end_date, bk.status, bk.check_in_date,
                   bk.check_out_date, bk.bed_space_id, bu.code AS building_code, r.room_number, bs.label AS bed_label,
                   r.room_type_id, rt.name AS room_type_name, bk.previous_booking_id, bk.note
            FROM bookings bk JOIN students s ON s.id = bk.student_id JOIN academic_terms t ON t.id = bk.term_id
            JOIN bed_spaces bs ON bs.id = bk.bed_space_id JOIN rooms r ON r.id = bs.room_id
            JOIN buildings bu ON bu.id = r.building_id JOIN room_types rt ON rt.id = r.room_type_id""";

    /** The locked booking with its term. */
    record Locked(long id, long studentId, long termId, String status, long bedSpaceId, Long applicationId,
                  LocalDate startDate, LocalDate endDate, String termStatus) {}

    private final JdbcClient jdbc;
    private final Clock clock;
    private final SettingsService settings;
    private final InspectionService inspections;

    public StayService(JdbcClient jdbc, Clock clock, SettingsService settings, InspectionService inspections) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.settings = settings;
        this.inspections = inspections;
    }

    // ---------------------------------------------------------------- reads

    @Transactional(readOnly = true)
    public BookingView get(long bookingId) {
        return jdbc.sql(BOOKING_SELECT + " WHERE bk.id = ?").param(bookingId).query(BookingView.class).optional()
                .orElseThrow(BusinessException::notFound);
    }

    /** Front desk: ASSIGNED/CHECKED_IN bookings of open or running terms whose student code or name matches. */
    @Transactional(readOnly = true)
    public List<BookingView> frontDesk(String q) {
        if (!StringUtils.hasText(q)) {
            return List.of();
        }
        return jdbc.sql(BOOKING_SELECT + " " + """
                         WHERE t.status IN ('OPEN', 'ACTIVE') AND bk.status IN ('ASSIGNED', 'CHECKED_IN')
                           AND (lower(s.student_code) LIKE :q OR lower(s.full_name) LIKE :q)
                         ORDER BY s.student_code, t.start_date LIMIT 50""")
                .param("q", "%" + q.trim().toLowerCase(Locale.ROOT) + "%").query(BookingView.class).list();
    }

    // ---------------------------------------------------------------- check-in (§4)

    @Transactional
    public BookingView checkIn(long bookingId, InspectionService.RecordInput input) {
        Locked b = lock(bookingId);
        if (b.status().equals("NO_SHOW")) {
            throw new BusinessException(HttpStatus.CONFLICT, "NO_SHOW", "Booking đã bị đánh dấu không đến nhận phòng");
        }
        requireStatus(b, "ASSIGNED");
        if (!b.termStatus().equals("OPEN") && !b.termStatus().equals("ACTIVE")) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "TERM_NOT_OPEN", "Kỳ của booking này đã đóng");
        }
        LocalDate today = today();
        LocalDate from = b.startDate().minusDays(settings.getInt(SettingKey.CHECKIN_EARLY_DAYS));
        if (today.isBefore(from)) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "TOO_EARLY",
                    "Chưa tới ngày nhận phòng: được nhận từ " + from.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")));
        }
        inspections.insert(bookingId, "CHECK_IN", inspections.items(input), input);
        jdbc.sql("UPDATE bookings SET status = 'CHECKED_IN', check_in_date = ? WHERE id = ?").params(today, bookingId).update();
        return get(bookingId);
    }

    // ---------------------------------------------------------------- helpers

    Locked lock(long bookingId) {
        return jdbc.sql("""
                        SELECT bk.id, bk.student_id, bk.term_id, bk.status, bk.bed_space_id, bk.application_id,
                               t.start_date, t.end_date, t.status AS term_status
                        FROM bookings bk JOIN academic_terms t ON t.id = bk.term_id WHERE bk.id = ? FOR UPDATE OF bk""")
                .param(bookingId).query(Locked.class).optional().orElseThrow(BusinessException::notFound);
    }

    static void requireStatus(Locked b, String... allowed) {
        if (!List.of(allowed).contains(b.status())) {
            throw new BusinessException(HttpStatus.CONFLICT, "INVALID_STATE",
                    "Không thực hiện được với booking đang ở trạng thái " + b.status());
        }
    }

    LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), ClockConfig.ZONE);
    }
}
