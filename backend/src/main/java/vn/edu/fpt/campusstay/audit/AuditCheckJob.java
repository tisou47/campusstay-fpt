package vn.edu.fpt.campusstay.audit;

import org.springframework.stereotype.Component;
import vn.edu.fpt.campusstay.common.ClockConfig;
import vn.edu.fpt.campusstay.jobs.DailyJob;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/**
 * Slice 15 spec 5.3. Days being caught up are skipped: the log is the same for all of them, so moving the demo clock a
 * month ahead checks (and hashes every photo) once, not thirty times.
 */
@Component
class AuditCheckJob implements DailyJob {

    private final AuditCheckService checks;
    private final Clock clock;

    AuditCheckJob(AuditCheckService checks, Clock clock) {
        this.checks = checks;
        this.clock = clock;
    }

    @Override
    public String name() {
        return "AUDIT_CHECK";
    }

    @Override
    public List<String> run(LocalDate day) {
        if (day.isBefore(LocalDate.ofInstant(clock.instant(), ClockConfig.ZONE))) {
            return List.of();
        }
        AuditCheckService.CheckView c = checks.run(null);
        if (c.passed()) {
            return List.of();
        }
        return List.of("Nhật ký kiểm toán không đạt: " + switch (c.errorKind()) {
            case "CONTENT" -> "nội dung bị sửa ở dòng " + c.brokenId();
            case "LINK" -> "chuỗi bị đứt ở dòng " + c.brokenId();
            case "TAIL" -> "dòng " + c.brokenId() + " từng kiểm tra đạt đã mất hoặc bị đổi";
            default -> c.badPhotos().size() + " ảnh bị sửa hoặc mất";
        });
    }
}
