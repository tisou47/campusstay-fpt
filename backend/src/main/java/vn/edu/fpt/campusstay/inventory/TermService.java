package vn.edu.fpt.campusstay.inventory;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.common.ClockConfig;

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
                           Instant registrationOpenAt, Instant registrationCloseAt, TermStatus status) {
        static TermView of(AcademicTerm t) {
            return new TermView(t.getId(), t.getSeason(), t.getYear(), t.getCode(), t.getName(), t.getStartDate(),
                    t.getEndDate(), t.getRenewalOpenAt(), t.getRenewalCloseAt(), t.getRegistrationOpenAt(),
                    t.getRegistrationCloseAt(), t.getStatus());
        }
    }

    static final Comparator<AcademicTerm> ORDER =
            Comparator.comparingInt(AcademicTerm::getYear).thenComparing(AcademicTerm::getSeason);

    private final AcademicTermRepository terms;
    private final TermPriceService prices;
    private final InventoryUsage usage;

    public TermService(AcademicTermRepository terms, TermPriceService prices, InventoryUsage usage) {
        this.terms = terms;
        this.prices = prices;
        this.usage = usage;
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
        AcademicTerm t = find(id);
        requireEditable(t);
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
        AcademicTerm t = find(id);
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
        return TermView.of(terms.saveAndFlush(t));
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
    }

    private static BusinessException invalidDates(String message) {
        return new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_DATES", message);
    }
}
