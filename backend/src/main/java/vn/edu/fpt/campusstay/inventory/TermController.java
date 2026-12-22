package vn.edu.fpt.campusstay.inventory;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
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
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/terms")
public class TermController {

    /** season/year are fixed after creation (they make the code); PUT ignores them. */
    public record TermRequest(
            @NotNull Season season,
            @NotNull @Min(2020) @Max(2100) Integer year,
            @Size(max = 50) String name,
            @NotNull LocalDate startDate,
            @NotNull LocalDate endDate,
            Instant renewalOpenAt,
            Instant renewalCloseAt,
            Instant registrationOpenAt,
            Instant registrationCloseAt) {}

    public record Round2Request(@NotNull Instant openAt, @NotNull Instant closeAt, @NotNull LocalDate moveInOn) {}

    public record StatusRequest(@NotNull TermStatus status) {}

    public record PriceRequest(@NotNull Long roomTypeId,
                               @DecimalMin("0") @Digits(integer = 12, fraction = 0) BigDecimal price) {}

    private final TermService service;
    private final TermPriceService prices;

    public TermController(TermService service, TermPriceService prices) {
        this.service = service;
        this.prices = prices;
    }

    @GetMapping
    List<TermService.TermView> list() {
        return service.list();
    }

    @GetMapping("/{id}")
    TermService.TermView get(@PathVariable long id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('DORM_MANAGER')")
    TermService.TermView create(@Valid @RequestBody TermRequest request) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('DORM_MANAGER')")
    TermService.TermView update(@PathVariable long id, @Valid @RequestBody TermRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('DORM_MANAGER')")
    void delete(@PathVariable long id) {
        service.delete(id);
    }

    @PostMapping("/{id}/status")
    @PreAuthorize("hasRole('DORM_MANAGER')")
    TermService.TermView changeStatus(@PathVariable long id, @Valid @RequestBody StatusRequest request) {
        return service.changeStatus(id, request.status());
    }

    @PutMapping("/{id}/round2")
    @PreAuthorize("hasRole('DORM_MANAGER')")
    TermService.TermView setRound2(@PathVariable long id, @Valid @RequestBody Round2Request request) {
        return service.setRound2(id, request);
    }

    @DeleteMapping("/{id}/round2")
    @PreAuthorize("hasRole('DORM_MANAGER')")
    TermService.TermView clearRound2(@PathVariable long id) {
        return service.clearRound2(id);
    }

    @GetMapping("/{id}/prices")
    List<TermPriceService.PriceView> prices(@PathVariable long id) {
        return prices.list(id);
    }

    @PutMapping("/{id}/prices")
    @PreAuthorize("hasRole('DORM_MANAGER')")
    List<TermPriceService.PriceView> putPrices(@PathVariable long id, @RequestBody List<@NotNull @Valid PriceRequest> request) {
        return prices.put(id, request);
    }

    @PostMapping("/{id}/prices/copy-from/{sourceTermId}")
    @PreAuthorize("hasRole('DORM_MANAGER')")
    Map<String, Integer> copyPrices(@PathVariable long id, @PathVariable long sourceTermId) {
        return Map.of("copied", prices.copy(id, sourceTermId));
    }
}
