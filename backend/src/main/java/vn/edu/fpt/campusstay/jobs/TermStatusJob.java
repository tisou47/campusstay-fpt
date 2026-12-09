package vn.edu.fpt.campusstay.jobs;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import vn.edu.fpt.campusstay.common.ClockConfig;
import vn.edu.fpt.campusstay.inventory.TermService;
import vn.edu.fpt.campusstay.inventory.TermService.TermView;
import vn.edu.fpt.campusstay.inventory.TermStatus;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Spec slice 5 §5.2, for day {@code d}: OPEN → ACTIVE once d ≥ start_date, ACTIVE → CLOSED once d > end_date, through
 * the slice-1 transition (forward only). DRAFT → OPEN stays the manager's call: a warning on the day renewal opens.
 */
@Component
class TermStatusJob implements DailyJob {

    private final TermService terms;
    private final JdbcClient jdbc;

    TermStatusJob(TermService terms, JdbcClient jdbc) {
        this.terms = terms;
        this.jdbc = jdbc;
    }

    @Override
    public String name() {
        return "TERM_STATUS";
    }

    @Override
    public List<String> run(LocalDate day) {
        List<String> out = new ArrayList<>();
        for (TermView t : terms.list()) {
            TermStatus status = t.status();
            if (status == TermStatus.OPEN && !day.isBefore(t.startDate())) {
                terms.changeStatus(t.id(), TermStatus.ACTIVE);
                status = TermStatus.ACTIVE;
                out.add("Kỳ " + t.name() + " bắt đầu, chuyển sang ACTIVE");
                long waiting = jdbc.sql("""
                                SELECT count(*) FROM room_applications WHERE term_id = ? AND status = 'PAID_WAITING_ALLOCATION'""")
                        .param(t.id()).query(Long.class).single();
                if (waiting > 0) {
                    out.add("Kỳ " + t.name() + ": còn " + waiting + " đơn đã trả tiền chưa được xếp phòng");
                }
            }
            if (status == TermStatus.ACTIVE && day.isAfter(t.endDate())) {
                terms.changeStatus(t.id(), TermStatus.CLOSED); // bookings keep their status: check-out is slice 7
                out.add("Kỳ " + t.name() + " kết thúc, chuyển sang CLOSED");
            }
            if (status == TermStatus.DRAFT && t.renewalOpenAt() != null
                    && LocalDate.ofInstant(t.renewalOpenAt(), ClockConfig.ZONE).equals(day)) {
                out.add("Kỳ " + t.name() + " đã tới ngày mở gia hạn nhưng chưa mở");
            }
        }
        return out;
    }
}
