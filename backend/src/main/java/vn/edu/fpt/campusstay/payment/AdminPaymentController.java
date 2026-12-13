package vn.edu.fpt.campusstay.payment;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.common.PageResult;

import java.math.BigDecimal;
import java.time.LocalDate;

/** The accountant's screen (spec slice 4 §7). Any staff member reads; matching and refunds are for the accountant and the manager. */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminPaymentController {

    public record MatchRequest(@NotNull Long invoiceId) {}

    public record RefundRequest(@NotNull LocalDate refundedOn, @NotBlank @Size(max = 100) String reference,
                                @Size(max = 500) String note) {}

    private final PaymentService payments;
    private final InvoiceService invoices;

    public AdminPaymentController(PaymentService payments, InvoiceService invoices) {
        this.payments = payments;
        this.invoices = invoices;
    }

    /** {@code from}/{@code to}: received date (Vietnam), inclusive. {@code q}: content, invoice code, student code or name. */
    @GetMapping("/payments/transactions")
    PageResult<InvoiceService.TransactionView> transactions(
            @RequestParam(required = false) TransactionResult result,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) BigDecimal minAmount,
            @RequestParam(required = false) BigDecimal maxAmount,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "false") boolean refundPending,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return payments.search(result, from, to, minAmount, maxAmount, q, refundPending, page, size);
    }

    @PostMapping("/payments/transactions/{id}/match")
    @PreAuthorize("hasAnyRole('ACCOUNTANT', 'DORM_MANAGER')")
    InvoiceService.TransactionView match(@PathVariable long id, @Valid @RequestBody MatchRequest r) {
        return payments.match(id, r.invoiceId());
    }

    @PostMapping("/payments/transactions/{id}/refund")
    @PreAuthorize("hasAnyRole('ACCOUNTANT', 'DORM_MANAGER')")
    InvoiceService.TransactionView refund(@PathVariable long id, @Valid @RequestBody RefundRequest r) {
        return payments.markRefunded(id, r.refundedOn(), r.reference(), r.note());
    }

    @GetMapping("/invoices")
    PageResult<InvoiceService.InvoiceView> invoices(@RequestParam(required = false) Long termId,
                                                    @RequestParam(required = false) InvoiceStatus status,
                                                    @RequestParam(required = false) String q,
                                                    @RequestParam(defaultValue = "0") int page,
                                                    @RequestParam(defaultValue = "50") int size) {
        return invoices.search(termId, status, q, page, size);
    }

    @GetMapping("/invoices/{id}")
    InvoiceService.InvoiceView invoice(@PathVariable long id) {
        return invoices.get(id);
    }

    public record WriteOffInput(@NotBlank @Size(min = 20, max = 500) String reason) {}

    /** Lát 23 (BR-BT-06): give up a debt nobody will pay. */
    @PostMapping("/invoices/{id}/write-off")
    @PreAuthorize("hasAnyRole('ACCOUNTANT', 'SUPER_ADMIN')")
    InvoiceService.InvoiceView writeOff(@PathVariable long id, @Valid @RequestBody WriteOffInput r) {
        return invoices.writeOff(id, r.reason());
    }
}
