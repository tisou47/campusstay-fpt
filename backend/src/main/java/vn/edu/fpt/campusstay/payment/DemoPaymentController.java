package vn.edu.fpt.campusstay.payment;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.auth.Role;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.student.SurveyService;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.Locale;
import java.util.UUID;

/**
 * Demo only ("Giả lập đã chuyển khoản"): a fake transfer that runs through the very service the webhook uses.
 * The bean does not exist outside the demo profile, so the path answers 404 there.
 */
@Profile("demo")
@RestController
public class DemoPaymentController {

    public record SimulateRequest(@NotBlank String invoiceCode, @NotNull @Positive BigDecimal amount) {}

    private final PaymentService payments;
    private final JdbcClient jdbc;
    private final Clock clock;
    private final SurveyService students;

    public DemoPaymentController(PaymentService payments, JdbcClient jdbc, Clock clock, SurveyService students) {
        this.payments = payments;
        this.jdbc = jdbc;
        this.clock = clock;
        this.students = students;
    }

    @PostMapping("/api/v1/demo/payments/simulate")
    InvoiceService.TransactionView simulate(@Valid @RequestBody SimulateRequest r) {
        String code = r.invoiceCode().trim().toUpperCase(Locale.ROOT);
        // B1: a student pays only their own invoice; someone else's answers like one that does not exist.
        Long owner = CurrentUser.hasRole(Role.STUDENT) ? students.currentStudentId() : null;
        if (!jdbc.sql("SELECT EXISTS (SELECT 1 FROM invoices WHERE code = :code AND student_id = COALESCE(:owner, student_id))")
                .param("code", code).param("owner", owner, java.sql.Types.BIGINT).query(Boolean.class).single()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "INVOICE_NOT_FOUND", "Không tìm thấy hóa đơn " + code);
        }
        if (r.amount().stripTrailingZeros().scale() > 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Số tiền phải là số nguyên");
        }
        long id = payments.receive("DEMO", UUID.randomUUID().toString(), r.amount(), "GIA LAP " + code,
                clock.instant(), null).orElseThrow();
        return payments.transaction(id);
    }
}
