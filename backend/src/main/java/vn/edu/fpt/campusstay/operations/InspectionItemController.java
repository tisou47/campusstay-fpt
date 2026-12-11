package vn.edu.fpt.campusstay.operations;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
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

import java.math.BigDecimal;
import java.util.List;

/** Any staff member reads the catalog; the dorm manager edits it. */
@RestController
@RequestMapping("/api/v1/admin/inspection-items")
public class InspectionItemController {

    public record ItemRequest(
            @NotBlank @Pattern(regexp = "^[A-Z0-9_-]{1,30}$", message = "Mã chỉ gồm chữ HOA không dấu, số, _ và -") String code,
            @NotBlank @Size(max = 100) String name,
            @NotNull @Min(0) @Max(9999) Integer sortOrder,
            @NotNull @PositiveOrZero @Digits(integer = 12, fraction = 0) BigDecimal damagePrice,
            Boolean active,
            @NotNull @Pattern(regexp = "PERSONAL|SHARED", message = "Phạm vi là PERSONAL hoặc SHARED") String scope,
            @NotBlank @Size(max = 50) String category) {}

    private final InspectionItemService service;

    public InspectionItemController(InspectionItemService service) {
        this.service = service;
    }

    @GetMapping
    List<InspectionItemService.ItemView> list() {
        return service.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('DORM_MANAGER')")
    InspectionItemService.ItemView create(@Valid @RequestBody ItemRequest r) {
        return service.create(r);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('DORM_MANAGER')")
    InspectionItemService.ItemView update(@PathVariable long id, @Valid @RequestBody ItemRequest r) {
        return service.update(id, r);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('DORM_MANAGER')")
    void delete(@PathVariable long id) {
        service.delete(id);
    }
}
