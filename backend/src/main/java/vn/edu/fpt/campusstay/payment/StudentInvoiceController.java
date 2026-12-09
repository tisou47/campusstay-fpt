package vn.edu.fpt.campusstay.payment;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.student.SurveyService;

import java.util.List;

/** The student's own invoices; another student's answers 404. */
@RestController
@RequestMapping("/api/v1/me/invoices")
public class StudentInvoiceController {

    private final InvoiceService invoices;
    private final SurveyService me;

    public StudentInvoiceController(InvoiceService invoices, SurveyService me) {
        this.invoices = invoices;
        this.me = me;
    }

    @GetMapping
    List<InvoiceService.InvoiceView> mine() {
        return invoices.mine(me.currentStudentId());
    }

    @GetMapping("/{id}")
    InvoiceService.InvoiceView one(@PathVariable long id) {
        return invoices.mine(me.currentStudentId(), id);
    }
}
