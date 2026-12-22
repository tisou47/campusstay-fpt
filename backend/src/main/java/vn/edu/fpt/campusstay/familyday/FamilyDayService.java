package vn.edu.fpt.campusstay.familyday;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.common.ClockConfig;
import vn.edu.fpt.campusstay.common.PageResult;
import vn.edu.fpt.campusstay.selfservice.NotificationService;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * Family days for the dorm manager (spec 2026-12-23 ngay-gia-dinh 5.1): creating one publishes it, and it is never
 * edited. Whoever changes a day, its registrations or its guests locks the day's row first ({@link #lock}).
 */
@Service
public class FamilyDayService {

    /** Students {@code s} living in one of the buildings of {@code family_days d}. */
    static final String RESIDENT = """
            EXISTS (SELECT 1 FROM bookings b JOIN bed_spaces bs ON bs.id = b.bed_space_id JOIN rooms r ON r.id = bs.room_id
                    JOIN family_day_buildings x ON x.building_id = r.building_id AND x.family_day_id = d.id
                    WHERE b.student_id = s.id AND b.status IN ('CHECKED_IN', 'OVERSTAY'))""";

    static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter MOMENT = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy").withZone(ClockConfig.ZONE);

    public record SlotInput(@NotNull LocalTime startsAt, @NotNull LocalTime endsAt, @NotNull @Min(1) @Max(5000) Integer capacity) {}

    public record CreateRequest(@NotBlank @Size(max = 120) String title, @NotBlank @Size(max = 200) String area,
                                @Size(max = 2000) String note, @NotEmpty List<@NotNull Long> buildingIds, @NotNull LocalDate heldOn,
                                @NotNull Instant registrationClosesAt, @NotNull @Min(1) @Max(10) Integer maxGuests,
                                @NotEmpty @Size(max = 12) List<@NotNull @Valid SlotInput> slots) {}

    /** {@code inside} counts the overdue ones too, {@code arrived} those who left. */
    public record SlotView(long id, Instant startsAt, Instant endsAt, int capacity, long registered, long arrived, long inside,
                           long overdue, long noShow) {}

    /** {@code status}: UPCOMING (also while it runs), ENDED or CANCELLED. */
    public record DayView(long id, String title, String area, String note, LocalDate heldOn, List<String> buildingCodes,
                          Instant registrationClosesAt, int maxGuests, String status, String cancelReason, String createdBy,
                          Instant createdAt, boolean canCancel, List<SlotView> slots) {}

    record Day(long id, String title, String area, String note, LocalDate heldOn, Instant registrationClosesAt, int maxGuests,
               Instant cancelledAt, String cancelReason, String createdBy, Instant createdAt) {}

    private final JdbcClient jdbc;
    private final Clock clock;
    private final AuditService audit;
    private final NotificationService notifications;

    FamilyDayService(JdbcClient jdbc, Clock clock, AuditService audit, NotificationService notifications) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.audit = audit;
        this.notifications = notifications;
    }

    @Transactional
    public DayView create(CreateRequest in) {
        List<SlotInput> slots = in.slots().stream().sorted(Comparator.comparing(SlotInput::startsAt)).toList();
        for (int i = 0; i < slots.size(); i++) {
            if (!slots.get(i).endsAt().isAfter(slots.get(i).startsAt()) || i > 0 && slots.get(i).startsAt().isBefore(slots.get(i - 1).endsAt())) {
                throw invalid("SLOTS_INVALID", "Khung giờ phải kết thúc sau khi bắt đầu và không chồng lên khung khác");
            }
        }
        if (!in.registrationClosesAt().isAfter(clock.instant())
                || in.registrationClosesAt().isAfter(at(in.heldOn(), slots.getFirst().startsAt()))) {
            throw invalid("REGISTRATION_CLOSES_INVALID", "Hạn đăng ký phải ở tương lai và không muộn hơn lúc khung giờ đầu tiên bắt đầu");
        }
        String note = in.note() == null || in.note().isBlank() ? null : in.note().strip();
        long id = jdbc.sql("""
                        INSERT INTO family_days (title, area, note, held_on, registration_closes_at, max_guests, created_by, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?) RETURNING id""")
                .params(in.title().strip(), in.area().strip(), note, in.heldOn(), Timestamp.from(in.registrationClosesAt()), in.maxGuests(),
                        CurrentUser.id(), now())
                .query(Long.class).single();
        for (long building : new TreeSet<>(in.buildingIds())) {
            if (jdbc.sql("INSERT INTO family_day_buildings (family_day_id, building_id) SELECT ?, id FROM buildings WHERE id = ?")
                    .params(id, building).update() == 0) {
                throw BusinessException.notFound();
            }
        }
        for (SlotInput s : slots) {
            jdbc.sql("INSERT INTO family_day_slots (family_day_id, starts_at, ends_at, capacity) VALUES (?, ?, ?, ?)")
                    .params(id, Timestamp.from(at(in.heldOn(), s.startsAt())), Timestamp.from(at(in.heldOn(), s.endsAt())), s.capacity()).update();
        }
        DayView view = view(id);
        audit.record("FAMILY_DAY_CREATE", AuditTarget.familyDay(id), null,
                Map.of("title", view.title(), "heldOn", view.heldOn().toString(), "buildings", view.buildingCodes()), null);
        List<Long> phones = jdbc.sql("SELECT s.id FROM students s JOIN users u ON u.student_id = s.id AND u.enabled JOIN family_days d ON d.id = ? WHERE "
                        + RESIDENT + " AND EXISTS (SELECT 1 FROM device_tokens t WHERE t.student_id = s.id) ORDER BY s.id")
                .param(id).query(Long.class).list();
        notifications.pushOnly(phones, view.title(), "Người thân của bạn có thể tới thăm ngày " + DATE.format(view.heldOn()) + " tại "
                + view.area() + ". Đăng ký trước " + MOMENT.format(view.registrationClosesAt()) + ".");
        return view;
    }

    @Transactional
    public DayView cancel(long id, String reason) {
        Day day = lock(id);
        requireNotCancelled(day);
        if (ended(id)) {
            throw conflict("FAMILY_DAY_ENDED", "Ngày gia đình này đã kết thúc");
        }
        if (anyoneCameIn(id)) {
            throw conflict("FAMILY_DAY_STARTED", "Đã có người thân vào, không hủy được nữa");
        }
        jdbc.sql("UPDATE family_days SET cancelled_by = ?, cancelled_at = ?, cancel_reason = ? WHERE id = ?")
                .params(CurrentUser.id(), now(), reason, id).update();
        audit.record("FAMILY_DAY_CANCEL", AuditTarget.familyDay(id), null, null, reason);
        jdbc.sql("SELECT student_id FROM family_day_registrations WHERE family_day_id = ? AND cancelled_at IS NULL ORDER BY student_id")
                .param(id).query(Long.class).list()
                .forEach(s -> notifications.notify(s, "Ngày gia đình đã bị hủy", day.title() + " ngày " + DATE.format(day.heldOn())
                        + " đã bị hủy. Lý do: " + reason + ". Hãy báo cho người thân của bạn."));
        return view(id);
    }

    @Transactional(readOnly = true)
    public PageResult<DayView> list(int page, int size) {
        List<DayView> items = jdbc.sql("SELECT id FROM family_days ORDER BY held_on DESC, id DESC LIMIT ? OFFSET ?")
                .params(size, (long) page * size).query(Long.class).list().stream().map(this::view).toList();
        return new PageResult<>(items, jdbc.sql("SELECT count(*) FROM family_days").query(Long.class).single(), page, size);
    }

    @Transactional(readOnly = true)
    public DayView view(long id) {
        Day d = day(id, "");
        List<SlotView> slots = jdbc.sql("""
                        SELECT sl.id, sl.starts_at, sl.ends_at, sl.capacity, count(g.id) AS registered, count(g.checked_in_at) AS arrived,
                               count(*) FILTER (WHERE g.status IN ('INSIDE', 'OVERDUE')) AS inside,
                               count(*) FILTER (WHERE g.status = 'OVERDUE') AS overdue,
                               count(*) FILTER (WHERE g.status = 'NO_SHOW') AS no_show
                        FROM family_day_slots sl LEFT JOIN (%s) g ON g.slot_id = sl.id
                        WHERE sl.family_day_id = :day GROUP BY sl.id ORDER BY sl.starts_at""".formatted(GuestDeskService.GUESTS))
                .param("day", id).param("now", now()).query(SlotView.class).list();
        String status = d.cancelledAt() != null ? "CANCELLED" : ended(id) ? "ENDED" : "UPCOMING";
        return new DayView(d.id(), d.title(), d.area(), d.note(), d.heldOn(), buildingCodes(id), d.registrationClosesAt(), d.maxGuests(),
                status, d.cancelReason(), d.createdBy(), d.createdAt(), status.equals("UPCOMING") && !anyoneCameIn(id), slots);
    }

    // ---- shared with the student's and the desk's side ----

    /** The day, held until the transaction ends: its places, cancelling and letting guests in happen one at a time. */
    Day lock(long id) {
        return day(id, " FOR UPDATE OF d");
    }

    private Day day(long id, String suffix) {
        return jdbc.sql("""
                        SELECT d.id, d.title, d.area, d.note, d.held_on, d.registration_closes_at, d.max_guests, d.cancelled_at,
                               d.cancel_reason, coalesce(u.full_name, u.email) AS created_by, d.created_at
                        FROM family_days d JOIN users u ON u.id = d.created_by WHERE d.id = ?""" + suffix)
                .param(id).query(Day.class).optional().orElseThrow(BusinessException::notFound);
    }

    List<String> buildingCodes(long id) {
        return jdbc.sql("SELECT b.code FROM family_day_buildings x JOIN buildings b ON b.id = x.building_id WHERE x.family_day_id = ? ORDER BY b.code")
                .param(id).query(String.class).list();
    }

    static void requireNotCancelled(Day day) {
        if (day.cancelledAt() != null) {
            throw conflict("FAMILY_DAY_CANCELLED", "Ngày gia đình này đã bị hủy");
        }
    }

    static BusinessException conflict(String code, String message) {
        return new BusinessException(HttpStatus.CONFLICT, code, message);
    }

    static BusinessException invalid(String code, String message) {
        return new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, code, message);
    }

    private boolean ended(long id) {
        return jdbc.sql("SELECT max(ends_at) <= ? FROM family_day_slots WHERE family_day_id = ?").params(now(), id).query(Boolean.class).single();
    }

    private boolean anyoneCameIn(long id) {
        return jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM family_day_guests g JOIN family_day_registrations r ON r.id = g.registration_id
                                       WHERE r.family_day_id = ? AND g.checked_in_at IS NOT NULL)""")
                .param(id).query(Boolean.class).single();
    }

    private static Instant at(LocalDate day, LocalTime time) {
        return day.atTime(time).atZone(ClockConfig.ZONE).toInstant();
    }

    private Timestamp now() {
        return Timestamp.from(clock.instant());
    }
}
