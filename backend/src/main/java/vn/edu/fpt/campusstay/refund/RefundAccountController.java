package vn.edu.fpt.campusstay.refund;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.student.SurveyService;

/** The student's own refund account, shown in full to them (spec 6.1). */
@RestController
@RequestMapping("/api/v1/me/refund-account")
public class RefundAccountController {

    private final RefundAccountService accounts;
    private final SurveyService students;

    public RefundAccountController(RefundAccountService accounts, SurveyService students) {
        this.accounts = accounts;
        this.students = students;
    }

    @GetMapping
    ResponseEntity<RefundAccountService.Account> get() {
        return accounts.get(students.currentStudentId()).map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PutMapping
    RefundAccountService.Account put(@Valid @RequestBody RefundAccountService.AccountInput in) {
        return accounts.put(students.currentStudentId(), in);
    }
}
