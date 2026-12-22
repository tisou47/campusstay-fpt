package vn.edu.fpt.campusstay.familyday;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.common.ClockConfig;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Family days as a resident sees them, and the registration of their guests for one slot (spec 5.2). */
@Service
public class StudentFamilyDayService {

    private static final int ADULT_AGE = 18;

    public record GuestInput(@NotBlank @Size(min = 2, max = 100) String fullName, @NotBlank @Size(max = 40) String relationship,
                             @NotNull Integer birthYear) {

        public GuestInput {
            fullName = fullName == null ? null : fullName.strip();
            relationship = relationship == null ? null : relationship.strip();
        }
    }

    public record SlotView(long id, Instant startsAt, Instant endsAt, int remaining) {}

    public record GuestView(long id, String fullName, String relationship, Integer birthYear, String status) {}

    public record RegistrationView(long slotId, Instant startsAt, Instant endsAt, boolean canCancel, List<GuestView> guests) {}

    public record DayView(long id, String title, String area, String note, LocalDate heldOn, List<String> buildingCodes,
                          Instant registrationClosesAt, int maxGuests, String cancelReason, boolean canRegister, List<SlotView> slots,
                          RegistrationView registration) {}

    private record Row(long id, String title, String area, String note, LocalDate heldOn, Instant registrationClosesAt, int maxGuests,
                       String cancelReason, boolean resident) {}

    private record Registration(long id, long slotId, Instant startsAt, Instant endsAt) {}

    private final JdbcClient jdbc;
    private final Clock clock;
    private final AuditService audit;
    private final FamilyDayService days;

    StudentFamilyDayService(JdbcClient jdbc, Clock clock, AuditService audit, FamilyDayService days) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.audit = audit;
        this.days = days;
    }

    /** Days from today on of the student's building, and theirs elsewhere, cancelled, or past while a guest is still inside. */
    @Transactional(readOnly = true)
    public List<DayView> list(long studentId) {
        return jdbc.sql("SELECT * FROM (" + ROWS + """
                        ) v WHERE v.held_on >= :today AND (v.resident AND v.cancel_reason IS NULL OR EXISTS (
                                SELECT 1 FROM family_day_registrations r
                                WHERE r.family_day_id = v.id AND r.student_id = :student AND r.cancelled_at IS NULL))
                            OR EXISTS (SELECT 1 FROM family_day_guests g JOIN family_day_registrations r ON r.id = g.registration_id
                                WHERE r.family_day_id = v.id AND r.student_id = :student AND r.cancelled_at IS NULL
                                  AND g.checked_in_at IS NOT NULL AND g.checked_out_at IS NULL)
                        ORDER BY v.held_on, v.id""")
                .param("student", studentId).param("today", today()).query(Row.class).list().stream().map(r -> view(r, studentId)).toList();
    }

    private static final String ROWS = """
            SELECT d.id, d.title, d.area, d.note, d.held_on, d.registration_closes_at, d.max_guests, d.cancel_reason,
                   """ + FamilyDayService.RESIDENT + """
             AS resident
            FROM family_days d JOIN students s ON s.id = :student""";

    @Transactional
    public DayView register(long studentId, long dayId, long slotId, List<GuestInput> guests) {
        FamilyDayService.Day day = days.lock(dayId);
        Row row = row(studentId, dayId);
        if (!row.resident() || row.cancelReason() != null || row.heldOn().isBefore(today())) {
            throw BusinessException.notFound();
        }
        if (!clock.instant().isBefore(day.registrationClosesAt())) {
            throw FamilyDayService.conflict("REGISTRATION_CLOSED", "Đã hết hạn đăng ký ngày gia đình này");
        }
        if (registration(studentId, dayId).isPresent()) {
            throw FamilyDayService.conflict("ALREADY_REGISTERED", "Bạn đã đăng ký ngày này. Muốn đổi thì hủy đăng ký cũ trước");
        }
        int year = day.heldOn().getYear();
        if (guests.size() > day.maxGuests()) {
            throw FamilyDayService.invalid("TOO_MANY_GUESTS", "Mỗi sinh viên đăng ký tối đa " + day.maxGuests() + " người thân");
        }
        if (guests.stream().anyMatch(g -> g.birthYear() < 1900 || g.birthYear() > year)) {
            throw FamilyDayService.invalid("BIRTH_YEAR_INVALID", "Năm sinh phải từ 1900 đến " + year);
        }
        if (guests.stream().noneMatch(g -> year - g.birthYear() >= ADULT_AGE)) {
            throw FamilyDayService.invalid("ADULT_REQUIRED", "Phải có ít nhất một người từ " + ADULT_AGE + " tuổi");
        }
        int remaining = slots(dayId).stream().filter(s -> s.id() == slotId).findFirst().orElseThrow(BusinessException::notFound).remaining();
        if (guests.size() > remaining) {
            throw new BusinessException(HttpStatus.CONFLICT, "SLOT_FULL", remaining == 0 ? "Khung giờ này đã hết chỗ"
                    : "Khung giờ này chỉ còn " + remaining + " chỗ", Map.of("remaining", remaining));
        }
        long id = jdbc.sql("INSERT INTO family_day_registrations (family_day_id, slot_id, student_id, created_at) VALUES (?, ?, ?, ?) RETURNING id")
                .params(dayId, slotId, studentId, now()).query(Long.class).single();
        guests.forEach(g -> jdbc.sql("INSERT INTO family_day_guests (registration_id, full_name, relationship, birth_year) VALUES (?, ?, ?, ?)")
                .params(id, g.fullName(), g.relationship(), g.birthYear()).update());
        audit.record("FAMILY_DAY_REGISTER", AuditTarget.familyDay(dayId), null, Map.of("studentId", studentId, "guests", guests.size()), null);
        return view(row, studentId);
    }

    @Transactional
    public DayView cancel(long studentId, long dayId) {
        FamilyDayService.Day day = days.lock(dayId);
        Registration r = registration(studentId, dayId).orElseThrow(BusinessException::notFound);
        FamilyDayService.requireNotCancelled(day);
        if (!canCancel(r)) {
            throw FamilyDayService.conflict("FAMILY_DAY_STARTED", "Khung giờ đã bắt đầu hoặc người thân đã vào, không hủy được nữa");
        }
        jdbc.sql("UPDATE family_day_registrations SET cancelled_at = ? WHERE id = ?").params(now(), r.id()).update();
        audit.record("FAMILY_DAY_UNREGISTER", AuditTarget.familyDay(dayId), null, Map.of("studentId", studentId), null);
        return view(row(studentId, dayId), studentId);
    }

    private Row row(long studentId, long dayId) {
        return jdbc.sql(ROWS + " WHERE d.id = :day").param("student", studentId).param("day", dayId).query(Row.class).single();
    }

    private DayView view(Row d, long studentId) {
        Optional<Registration> mine = registration(studentId, d.id());
        List<SlotView> slots = slots(d.id());
        boolean canRegister = mine.isEmpty() && d.resident() && d.cancelReason() == null
                && clock.instant().isBefore(d.registrationClosesAt()) && slots.stream().anyMatch(s -> s.remaining() > 0);
        return new DayView(d.id(), d.title(), d.area(), d.note(), d.heldOn(), days.buildingCodes(d.id()), d.registrationClosesAt(), d.maxGuests(),
                d.cancelReason(), canRegister, slots, mine.map(r -> new RegistrationView(r.slotId(), r.startsAt(), r.endsAt(),
                d.cancelReason() == null && canCancel(r), guests(r.id()))).orElse(null));
    }

    private List<SlotView> slots(long dayId) {
        return jdbc.sql("""
                        SELECT sl.id, sl.starts_at, sl.ends_at, sl.capacity - (SELECT count(*) FROM family_day_guests g
                               JOIN family_day_registrations r ON r.id = g.registration_id
                               WHERE r.slot_id = sl.id AND r.cancelled_at IS NULL) AS remaining
                        FROM family_day_slots sl WHERE sl.family_day_id = ? ORDER BY sl.starts_at""")
                .param(dayId).query(SlotView.class).list();
    }

    private List<GuestView> guests(long registrationId) {
        return jdbc.sql("SELECT g.id, g.full_name, g.relationship, g.birth_year, g.status FROM (" + GuestDeskService.GUESTS
                        + ") g WHERE g.registration_id = :registration ORDER BY g.id")
                .param("now", now()).param("registration", registrationId).query(GuestView.class).list();
    }

    private Optional<Registration> registration(long studentId, long dayId) {
        return jdbc.sql("""
                        SELECT r.id, r.slot_id, sl.starts_at, sl.ends_at FROM family_day_registrations r JOIN family_day_slots sl ON sl.id = r.slot_id
                        WHERE r.student_id = ? AND r.family_day_id = ? AND r.cancelled_at IS NULL""")
                .params(studentId, dayId).query(Registration.class).optional();
    }

    private boolean canCancel(Registration r) {
        return clock.instant().isBefore(r.startsAt())
                && jdbc.sql("SELECT NOT EXISTS (SELECT 1 FROM family_day_guests WHERE registration_id = ? AND checked_in_at IS NOT NULL)")
                .param(r.id()).query(Boolean.class).single();
    }

    private LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), ClockConfig.ZONE);
    }

    private Timestamp now() {
        return Timestamp.from(clock.instant());
    }
}
