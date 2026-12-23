package vn.edu.fpt.campusstay.forecast;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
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
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.inventory.Season;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Terms from before the system, entered by hand by the manager (spec du-bao-ky-toi 5.1). */
@Service
public class PastTermService {

    public record RoomInput(@NotNull Long roomTypeId, @NotNull Gender gender, @NotNull @Min(0) Integer beds,
                            @NotNull @Min(0) Integer residents, @Min(0) Integer renewals) {}

    public record PastTermInput(@NotNull Season season, @NotNull @Min(2000) @Max(2100) Integer year,
                                @DecimalMin("0") @DecimalMax("100") BigDecimal latePercent,
                                @NotBlank @Size(max = 200) String source, @NotEmpty List<@NotNull @Valid RoomInput> rooms) {}

    public record RoomView(long roomTypeId, String roomTypeName, Gender gender, int beds, int residents, Integer renewals) {}

    public record PastTermView(long id, Season season, int year, String name, BigDecimal latePercent, String source,
                               List<RoomView> rooms) {}

    private record RoomKey(long roomTypeId, Gender gender) {}

    private record Head(long id, Season season, int year, BigDecimal latePercent, String source) {}

    private final JdbcClient jdbc;
    private final AuditService audit;
    private final Clock clock;

    public PastTermService(JdbcClient jdbc, AuditService audit, Clock clock) {
        this.jdbc = jdbc;
        this.audit = audit;
        this.clock = clock;
    }

    /** Newest first. */
    @Transactional(readOnly = true)
    public List<PastTermView> list() {
        return jdbc.sql("SELECT id, season, year, late_percent, source FROM past_terms ORDER BY year DESC, "
                        + "array_position(ARRAY['SPRING', 'SUMMER', 'FALL'], season::text) DESC")
                .query(Head.class).list().stream().map(this::view).toList();
    }

    @Transactional
    public PastTermView create(PastTermInput in) {
        check(in, null);
        // The unique key settles a race between two managers: GlobalExceptionHandler answers 409 PAST_TERM_EXISTS.
        long id = jdbc.sql("""
                        INSERT INTO past_terms (season, year, late_percent, source, updated_at, updated_by)
                        VALUES (?, ?, ?, ?, now(), ?) RETURNING id""")
                .params(in.season().name(), in.year(), in.latePercent(), in.source().trim(), CurrentUser.id())
                .query(Long.class).single();
        writeRooms(id, in.rooms());
        PastTermView after = get(id);
        audit.record("PAST_TERM_CREATE", AuditTarget.pastTerm(id), null, after, null);
        return after;
    }

    @Transactional
    public PastTermView update(long id, PastTermInput in) {
        PastTermView before = lock(id);
        check(in, id);
        jdbc.sql("""
                        UPDATE past_terms SET season = ?, year = ?, late_percent = ?, source = ?, updated_at = now(), updated_by = ?
                        WHERE id = ?""")
                .params(in.season().name(), in.year(), in.latePercent(), in.source().trim(), CurrentUser.id(), id).update();
        jdbc.sql("DELETE FROM past_term_rooms WHERE past_term_id = ?").param(id).update();
        writeRooms(id, in.rooms());
        PastTermView after = get(id);
        audit.record("PAST_TERM_UPDATE", AuditTarget.pastTerm(id), before, after, null);
        return after;
    }

    @Transactional
    public void delete(long id) {
        PastTermView before = lock(id);
        jdbc.sql("DELETE FROM past_terms WHERE id = ?").param(id).update();
        audit.record("PAST_TERM_DELETE", AuditTarget.pastTerm(id), before, null, null);
    }

    private PastTermView lock(long id) {
        jdbc.sql("SELECT id FROM past_terms WHERE id = ? FOR UPDATE").param(id).query(Long.class).optional()
                .orElseThrow(BusinessException::notFound);
        return get(id);
    }

    private PastTermView get(long id) {
        return view(jdbc.sql("SELECT id, season, year, late_percent, source FROM past_terms WHERE id = ?").param(id)
                .query(Head.class).single());
    }

    private PastTermView view(Head h) {
        List<RoomView> rooms = jdbc.sql("""
                        SELECT p.room_type_id, rt.name AS room_type_name, p.gender, p.beds, p.residents, p.renewals
                        FROM past_term_rooms p JOIN room_types rt ON rt.id = p.room_type_id
                        WHERE p.past_term_id = ? ORDER BY p.room_type_id, p.gender DESC""")
                .param(h.id()).query(RoomView.class).list();
        return new PastTermView(h.id(), h.season(), h.year(), h.season().displayName(h.year()), h.latePercent(), h.source(), rooms);
    }

    private void writeRooms(long id, List<RoomInput> rooms) {
        for (RoomInput r : rooms) {
            jdbc.sql("""
                            INSERT INTO past_term_rooms (past_term_id, room_type_id, gender, beds, residents, renewals)
                            VALUES (?, ?, ?, ?, ?, ?)""")
                    .params(id, r.roomTypeId(), r.gender().name(), r.beds(), r.residents(), r.renewals()).update();
        }
    }

    private void check(PastTermInput in, Long self) {
        LocalDate today = LocalDate.now(clock.withZone(ClockConfig.ZONE));
        if (TermHistory.seasonStart(in.season(), in.year()).plusMonths(4).isAfter(today)) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "PAST_TERM_NOT_OVER",
                    "Kỳ " + in.season().displayName(in.year()) + " chưa kết thúc nên chưa nhập được");
        }
        if (jdbc.sql("SELECT EXISTS (SELECT 1 FROM academic_terms WHERE season = ? AND year = ?)")
                .params(in.season().name(), in.year()).query(Boolean.class).single()) {
            throw exists("Kỳ " + in.season().displayName(in.year()) + " đã có trong hệ thống, số liệu lấy từ hệ thống");
        }
        if (jdbc.sql("SELECT EXISTS (SELECT 1 FROM past_terms WHERE season = ? AND year = ? AND id IS DISTINCT FROM ?)")
                .params(in.season().name(), in.year(), self).query(Boolean.class).single()) {
            throw exists("Kỳ " + in.season().displayName(in.year()) + " đã được nhập");
        }
        Map<Long, String> names = jdbc.sql("SELECT id, name FROM room_types").query()
                .listOfRows().stream().collect(Collectors.toMap(
                        r -> ((Number) r.get("id")).longValue(), r -> (String) r.get("name")));
        Set<RoomKey> seen = new HashSet<>();
        boolean anyBeds = false;
        for (RoomInput r : in.rooms()) {
            String name = names.get(r.roomTypeId());
            if (name == null) {
                throw numbers("Loại phòng không tồn tại");
            }
            String cell = name + ", " + (r.gender() == Gender.MALE ? "nam" : "nữ");
            if (!seen.add(new RoomKey(r.roomTypeId(), r.gender()))) {
                throw numbers(cell + ": nhập hai lần");
            }
            if (r.renewals() != null && r.renewals() > r.residents()) {
                throw numbers(cell + ": số gia hạn (" + r.renewals() + ") lớn hơn số người ở (" + r.residents() + ")");
            }
            if (r.residents() > 2 * r.beds()) {
                throw numbers(cell + ": số người ở (" + r.residents() + ") quá 2 lần số giường (" + r.beds() + "), kiểm tra lại");
            }
            anyBeds |= r.beds() > 0;
        }
        if (!anyBeds) {
            throw numbers("Cần ít nhất một loại phòng có giường");
        }
    }

    private static BusinessException exists(String message) {
        return new BusinessException(HttpStatus.CONFLICT, "PAST_TERM_EXISTS", message);
    }

    private static BusinessException numbers(String message) {
        return new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "PAST_TERM_NUMBERS", message);
    }
}
