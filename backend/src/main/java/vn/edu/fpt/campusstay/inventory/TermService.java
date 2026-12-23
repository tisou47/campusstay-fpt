package vn.edu.fpt.campusstay.inventory;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.common.ClockConfig;
import vn.edu.fpt.campusstay.forecast.TermHistory;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class TermService {

    public record TermView(long id, Season season, int year, String code, String name, LocalDate startDate,
                           LocalDate endDate, Instant renewalOpenAt, Instant renewalCloseAt,
                           Instant registrationOpenAt, Instant registrationCloseAt, TermStatus status,
                           Instant round2OpenAt, Instant round2CloseAt, LocalDate round2MoveInOn) {
        static TermView of(AcademicTerm t) {
            return new TermView(t.getId(), t.getSeason(), t.getYear(), t.getCode(), t.getName(), t.getStartDate(),
                    t.getEndDate(), t.getRenewalOpenAt(), t.getRenewalCloseAt(), t.getRegistrationOpenAt(),
                    t.getRegistrationCloseAt(), t.getStatus(), t.getRound2OpenAt(), t.getRound2CloseAt(),
                    t.getRound2MoveInOn());
        }
    }

    static final Comparator<AcademicTerm> ORDER =
            Comparator.comparingInt(AcademicTerm::getYear).thenComparing(AcademicTerm::getSeason);

    private final AcademicTermRepository terms;
    private final TermPriceService prices;
    private final InventoryUsage usage;
    private final AuditService audit;
    private final Clock clock;
    private final TermHistory history;

    public TermService(AcademicTermRepository terms, TermPriceService prices, InventoryUsage usage,
                       AuditService audit, Clock clock, TermHistory history) {
        this.history = history;
        this.terms = terms;
        this.prices = prices;
        this.usage = usage;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<TermView> list() {
        return terms.findAll().stream().sorted(ORDER).map(TermView::of).toList();
    }

    @Transactional(readOnly = true)
    public TermView get(long id) {
        return TermView.of(find(id));
    }

    /** The term right before this one in (year, season) order, if it was created. Used by renewals. */
    @Transactional(readOnly = true)
    public Optional<TermView> previousTerm(long termId) {
        AcademicTerm t = find(termId);
        TermOrder.Key key = TermOrder.previous(t.getSeason(), t.getYear());
        return terms.findBySeasonAndYear(key.season(), key.year()).map(TermView::of);
    }

    @Transactional
    public TermView create(TermController.TermRequest r) {
        if (terms.existsBySeasonAndYear(r.season(), r.year())) {
            throw new BusinessException(HttpStatus.CONFLICT, "TERM_EXISTS",
                    "Kỳ " + r.season().displayName(r.year()) + " đã tồn tại");
        }
        AcademicTerm t = new AcademicTerm(r.season(), r.year());
        t.apply(r);
        validate(t, -1L);
        return TermView.of(terms.save(t));
    }

    @Transactional
    public TermView update(long id, TermController.TermRequest r) {
        AcademicTerm t = lock(id);
        requireEditable(t);
        if ((!r.startDate().equals(t.getStartDate()) || !r.endDate().equals(t.getEndDate())) && usage.termHasRound2Applications(id)) {
            throw new BusinessException(HttpStatus.CONFLICT, "ROUND2_HAS_APPLICATIONS",
                    "Đã có sinh viên đăng ký đợt 2 nên không đổi được ngày bắt đầu, ngày kết thúc kỳ");
        }
        t.apply(r);
        validate(t, id);
        return TermView.of(terms.saveAndFlush(t));
    }

    @Transactional
    public void delete(long id) {
        AcademicTerm t = find(id);
        if (t.getStatus() != TermStatus.DRAFT) {
            throw new BusinessException(HttpStatus.CONFLICT, "TERM_NOT_DELETABLE", "Chỉ xóa được kỳ đang ở trạng thái nháp");
        }
        if (usage.termHasApplications(id)) {
            throw new BusinessException(HttpStatus.CONFLICT, "IN_USE", "Kỳ đã có đơn đăng ký nên không xóa được");
        }
        terms.delete(t); // prices go with it (ON DELETE CASCADE)
    }

    @Transactional
    public TermView changeStatus(long id, TermStatus target) {
        AcademicTerm t = lock(id);
        if (target.ordinal() != t.getStatus().ordinal() + 1) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_TRANSITION",
                    "Không chuyển được từ " + t.getStatus() + " sang " + target + "; trạng thái chỉ đi tiến từng bước");
        }
        if (target == TermStatus.OPEN) {
            checkDates(t, true);
            List<TermPriceService.RoomTypeRef> missing = prices.missingPriceRoomTypes(id);
            if (!missing.isEmpty()) {
                throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "MISSING_PRICES",
                        "Chưa đặt giá cho loại phòng: " + String.join(", ", missing.stream().map(TermPriceService.RoomTypeRef::code).toList()),
                        Map.of("roomTypes", missing));
            }
        }
        t.setStatus(target);
        if (target == TermStatus.CLOSED) {
            history.snapshotBeds(id);
        }
        return TermView.of(terms.saveAndFlush(t));
    }

    /**
     * The term's second registration round (BR-DK-10). Once somebody applied in it only its closing time can change: their
     * invoices are priced from its move-in day.
     */
    @Transactional
    public TermView setRound2(long id, TermController.Round2Request r) {
        AcademicTerm t = lock(id);
        if (t.getStatus() != TermStatus.OPEN && t.getStatus() != TermStatus.ACTIVE) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "TERM_NOT_OPEN",
                    "Chỉ đặt đợt 2 cho kỳ đang mở đăng ký hoặc đang diễn ra");
        }
        if (!r.openAt().equals(t.getRound2OpenAt()) || !r.moveInOn().equals(t.getRound2MoveInOn())) {
            requireNoRound2Applications(id);
        }
        Map<String, Object> before = round2(t);
        t.setRound2(r.openAt(), r.closeAt(), r.moveInOn());
        checkDates(t, true);
        if (!r.closeAt().isAfter(clock.instant())) {
            throw invalidDates("Giờ đóng đợt 2 phải ở tương lai");
        }
        audit.record("TERM_ROUND2_SET", AuditTarget.term(id), before, round2(t), null);
        return TermView.of(terms.saveAndFlush(t));
    }

    @Transactional
    public TermView clearRound2(long id) {
        AcademicTerm t = lock(id);
        requireNoRound2Applications(id);
        audit.record("TERM_ROUND2_CLEAR", AuditTarget.term(id), round2(t), null, null);
        t.setRound2(null, null, null);
        return TermView.of(terms.saveAndFlush(t));
    }

    private void requireNoRound2Applications(long id) {
        if (usage.termHasRound2Applications(id)) {
            throw new BusinessException(HttpStatus.CONFLICT, "ROUND2_HAS_APPLICATIONS",
                    "Đã có sinh viên đăng ký đợt 2 nên chỉ đổi được giờ đóng");
        }
    }

    private static Map<String, Object> round2(AcademicTerm t) {
        return t.getRound2OpenAt() == null ? null : Map.of("openAt", t.getRound2OpenAt().toString(),
                "closeAt", t.getRound2CloseAt().toString(), "moveInOn", t.getRound2MoveInOn().toString());
    }

    private AcademicTerm lock(long id) {
        return terms.lockById(id).orElseThrow(BusinessException::notFound);
    }

    AcademicTerm find(long id) {
        return terms.findById(id).orElseThrow(BusinessException::notFound);
    }

    static void requireEditable(AcademicTerm t) {
        if (!t.isEditable()) {
            throw new BusinessException(HttpStatus.CONFLICT, "TERM_NOT_EDITABLE",
                    "Kỳ " + t.getName() + " đang " + t.getStatus() + " nên không sửa được");
        }
    }

    private void validate(AcademicTerm t, long selfId) {
        checkDates(t, t.getStatus() != TermStatus.DRAFT);
        List<String> overlapping = terms.findOverlapping(selfId, t.getStartDate(), t.getEndDate());
        if (!overlapping.isEmpty()) {
            throw new BusinessException(HttpStatus.CONFLICT, "TERM_OVERLAP",
                    "Khoảng ngày trùng với kỳ " + String.join(", ", overlapping));
        }
    }

    /**
     * start < end, and renewalOpen < renewalClose ≤ registrationOpen < registrationClose ≤ start (00:00 VN).
     * Blank milestones are skipped while DRAFT; {@code complete} requires all of them.
     */
    private static void checkDates(AcademicTerm t, boolean complete) {
        if (!t.getStartDate().isBefore(t.getEndDate())) {
            throw invalidDates("Ngày bắt đầu phải trước ngày kết thúc");
        }
        Instant[] points = {t.getRenewalOpenAt(), t.getRenewalCloseAt(), t.getRegistrationOpenAt(),
                t.getRegistrationCloseAt(), t.getStartDate().atStartOfDay(ClockConfig.ZONE).toInstant()};
        boolean[] strictBefore = {false, true, false, true, false}; // link from points[i-1] to points[i]
        Instant previous = null;
        boolean strict = false;
        for (int i = 0; i < points.length; i++) {
            strict |= strictBefore[i];
            if (points[i] == null) {
                if (complete) {
                    throw invalidDates("Cần nhập đủ các mốc gia hạn và đăng ký trước khi mở kỳ");
                }
                continue;
            }
            if (previous != null && (strict ? !previous.isBefore(points[i]) : previous.isAfter(points[i]))) {
                throw invalidDates("Các mốc phải theo thứ tự: mở gia hạn < đóng gia hạn ≤ mở đăng ký < đóng đăng ký ≤ ngày bắt đầu kỳ");
            }
            previous = points[i];
            strict = false;
        }
        if (t.getRound2OpenAt() != null) {
            checkRound2(t);
        }
    }

    private static void checkRound2(AcademicTerm t) {
        if (t.getRound2MoveInOn().isBefore(t.getStartDate()) || !t.getRound2MoveInOn().isBefore(t.getEndDate())) {
            throw invalidDates("Ngày vào ở của đợt 2 phải nằm trong kỳ, trước ngày kết thúc");
        }
        if (t.getRegistrationCloseAt().isAfter(t.getRound2OpenAt()) || !t.getRound2OpenAt().isBefore(t.getRound2CloseAt())
                || t.getRound2CloseAt().isAfter(t.getRound2MoveInOn().atStartOfDay(ClockConfig.ZONE).toInstant())) {
            throw invalidDates("Đợt 2 phải theo thứ tự: đóng đăng ký đợt 1 ≤ mở đợt 2 < đóng đợt 2 ≤ ngày vào ở");
        }
    }

    private static BusinessException invalidDates(String message) {
        return new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_DATES", message);
    }
}
