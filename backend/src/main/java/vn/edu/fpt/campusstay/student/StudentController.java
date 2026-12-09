package vn.edu.fpt.campusstay.student;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.common.PageResult;

@RestController
@RequestMapping("/api/v1/admin/students")
public class StudentController {

    static final String CAN_EDIT = "hasAnyRole('SUPER_ADMIN', 'DORM_MANAGER')";

    /** {@code studentCode} is read on create only; it cannot be changed afterwards. */
    public record StudentRequest(
            @Size(max = 20) String studentCode,
            @NotBlank @Size(max = 100) String fullName,
            @NotBlank @Size(max = 255) String email, // format checked after trimming, by the service
            @NotNull Gender gender,
            @Size(max = 10) String cohort,
            @Size(max = 10) String major,
            AcademicStatus academicStatus) {}

    private final StudentService service;
    private final StudentImportService importService;

    public StudentController(StudentService service, StudentImportService importService) {
        this.importService = importService;
        this.service = service;
    }

    @GetMapping
    PageResult<StudentService.StudentView> list(@RequestParam(required = false) String q,
                                                @RequestParam(required = false) String cohort,
                                                @RequestParam(required = false) String major,
                                                @RequestParam(required = false) Gender gender,
                                                @RequestParam(required = false) AcademicStatus status,
                                                @RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "50") int size) {
        return service.search(q, cohort, major, gender, status, page, size);
    }

    /** Survey answers are shown to dorm managers only. */
    @GetMapping("/{id}")
    StudentService.StudentView get(@PathVariable long id, Authentication auth) {
        boolean manager = auth.getAuthorities().stream().anyMatch(a -> "ROLE_DORM_MANAGER".equals(a.getAuthority()));
        return service.get(id, manager);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(CAN_EDIT)
    StudentService.StudentView create(@Valid @RequestBody StudentRequest request) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize(CAN_EDIT)
    StudentService.StudentView update(@PathVariable long id, @Valid @RequestBody StudentRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(CAN_EDIT)
    void delete(@PathVariable long id) {
        service.delete(id);
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(CAN_EDIT)
    ImportReport importFile(@RequestParam("file") MultipartFile file, @RequestParam(defaultValue = "true") boolean dryRun) {
        return importService.importFile(file, dryRun);
    }

    @GetMapping("/import-template")
    ResponseEntity<byte[]> importTemplate() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"mau-nhap-sinh-vien.xlsx\"")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(importService.template());
    }
}
