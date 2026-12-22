package vn.edu.fpt.campusstay.payment;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.student.SurveyService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** "I have transferred": the student reports, the accountant records or matches the money, or the report is rejected. */
@RestController
@RequestMapping("/api/v1")
public class PaymentReportController {

    public record ReportInput(@NotNull @DecimalMin("1") @Digits(integer = 12, fraction = 0) BigDecimal amount,
                              @NotNull LocalDate transferredOn, @Size(max = 60) String reference) {}

    public record RecordInput(@NotBlank @Size(max = 60) String reference,
                              @NotNull @DecimalMin("1") @Digits(integer = 12, fraction = 0) BigDecimal amount,
                              @NotNull LocalDate receivedOn) {}

    public record RejectInput(@NotNull @Size(min = 10, max = 500) String reason) {

        public RejectInput {
            reason = reason == null ? null : reason.strip();
        }
    }

    private final PaymentReportService reports;
    private final SurveyService me;

    public PaymentReportController(PaymentReportService reports, SurveyService me) {
        this.reports = reports;
        this.me = me;
    }

    @PostMapping("/me/invoices/{id}/payment-report")
    @ResponseStatus(HttpStatus.CREATED)
    InvoiceService.InvoiceView report(@PathVariable long id, @Valid @RequestBody ReportInput r) {
        return reports.report(me.currentStudentId(), id, r.amount(), r.transferredOn(), r.reference());
    }

    @GetMapping("/admin/payment-reports")
    List<PaymentReportService.ReportView> list(@RequestParam(defaultValue = "WAITING") @Pattern(regexp = "WAITING|DECIDED") String status) {
        return reports.list(status.equals("WAITING"));
    }

    @PostMapping("/admin/payment-reports/{id}/record")
    @PreAuthorize("hasRole('ACCOUNTANT')")
    InvoiceService.TransactionView record(@PathVariable long id, @Valid @RequestBody RecordInput r) {
        return reports.record(id, r.reference(), r.amount(), r.receivedOn());
    }

    @PostMapping("/admin/payment-reports/{id}/reject")
    @PreAuthorize("hasAnyRole('ACCOUNTANT', 'DORM_MANAGER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reject(@PathVariable long id, @Valid @RequestBody RejectInput r) {
        reports.reject(id, r.reason());
    }
}
