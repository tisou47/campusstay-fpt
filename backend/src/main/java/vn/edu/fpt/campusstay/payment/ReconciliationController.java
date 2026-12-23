package vn.edu.fpt.campusstay.payment;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;

/** The bank statement against the system (spec doi-soat-ngan-hang 4.5): the accountant and the manager only. */
@RestController
@RequestMapping("/api/v1/admin/reconciliations")
@PreAuthorize("hasAnyRole('ACCOUNTANT', 'DORM_MANAGER')")
public class ReconciliationController {

    public record RecordInput(@NotNull Long invoiceId) {}

    public record CloseInput(@NotNull @Size(min = 10, max = 500) String note) {

        public CloseInput {
            note = note == null ? null : note.strip();
        }
    }

    private final ReconciliationService reconciliations;

    public ReconciliationController(ReconciliationService reconciliations) {
        this.reconciliations = reconciliations;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ReconciliationService.Detail compare(@RequestParam("file") MultipartFile file,
                                         @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                         @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) throws IOException {
        String name = file.getOriginalFilename();
        return reconciliations.compare(name == null ? "" : name, file.getBytes(), from, to);
    }

    @GetMapping
    List<ReconciliationService.Run> list() {
        return reconciliations.list();
    }

    @GetMapping("/template")
    ResponseEntity<byte[]> template() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"mau-sao-ke.xlsx\"")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(BankStatement.template());
    }

    @GetMapping("/{id}")
    ReconciliationService.Detail get(@PathVariable long id) {
        return reconciliations.get(id);
    }

    @PostMapping("/items/{id}/record")
    @PreAuthorize("hasRole('ACCOUNTANT')")
    ReconciliationService.Item record(@PathVariable long id, @Valid @RequestBody RecordInput r) {
        return reconciliations.record(id, r.invoiceId());
    }

    @PostMapping("/items/{id}/close")
    ReconciliationService.Item close(@PathVariable long id, @Valid @RequestBody CloseInput r) {
        return reconciliations.close(id, r.note());
    }
}
