package vn.edu.fpt.campusstay.selfservice;

import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.operations.StayService;

/** Slice 13 spec 6.3: the clerk's check-out review (any staff reads; front-desk staff and the manager write). */
@RestController
@RequestMapping("/api/v1/admin/bookings/{id}/checkout-review")
public class CheckoutReviewController {

    private final CheckoutReviewService reviews;

    public CheckoutReviewController(CheckoutReviewService reviews) {
        this.reviews = reviews;
    }

    @GetMapping
    CheckoutReviewService.ReviewDetail detail(@PathVariable long id) {
        return reviews.detail(id);
    }

    @PostMapping("/preview")
    @PreAuthorize("hasAnyRole('DORM_STAFF', 'DORM_MANAGER')")
    StayService.Settlement preview(@PathVariable long id, @Valid @RequestBody CheckoutReviewService.ReviewInput in) {
        return reviews.preview(id, in);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('DORM_STAFF', 'DORM_MANAGER')")
    CheckoutReviewService.ReviewDetail confirm(@PathVariable long id, @Valid @RequestBody CheckoutReviewService.ReviewInput in) {
        return reviews.confirm(id, in);
    }
}
