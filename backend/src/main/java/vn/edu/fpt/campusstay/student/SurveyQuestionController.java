package vn.edu.fpt.campusstay.student;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/survey-questions")
public class SurveyQuestionController {

    /** {@code code} is read on create only. {@code sortOrder} null on create = after the last question. */
    public record QuestionRequest(
            @NotBlank @Pattern(regexp = "^[A-Z0-9_]{1,30}$", message = "Mã chỉ gồm chữ HOA không dấu, số và _") String code,
            @NotBlank @Size(max = 255) String text,
            @NotBlank @Size(max = 100) String lowLabel,
            @NotBlank @Size(max = 100) String highLabel,
            @NotNull @Min(1) @Max(5) Integer weight,
            @Min(0) @Max(1_000_000) Integer sortOrder,
            Boolean active) {}

    private final SurveyService service;

    public SurveyQuestionController(SurveyService service) {
        this.service = service;
    }

    @GetMapping
    List<SurveyService.QuestionView> list() {
        return service.questions();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('DORM_MANAGER')")
    SurveyService.QuestionView create(@Valid @RequestBody QuestionRequest request) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('DORM_MANAGER')")
    SurveyService.QuestionView update(@PathVariable long id, @Valid @RequestBody QuestionRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('DORM_MANAGER')")
    void delete(@PathVariable long id) {
        service.delete(id);
    }
}
