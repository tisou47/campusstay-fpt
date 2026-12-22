package vn.edu.fpt.campusstay.operations;

import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.asset.AssetViews;
import vn.edu.fpt.campusstay.asset.RoomAssetService;
import vn.edu.fpt.campusstay.selfservice.CheckoutReviewService;

import java.util.List;

/** Front desk and stay operations for staff (any staff reads; front-desk staff and the manager write). */
@RestController
@RequestMapping("/api/v1/admin")
public class StayController {

    private final StayService stays;
    private final InspectionService inspections;
    private final CheckoutReviewService reviews;
    private final RoomAssetService assets;
    private final LateCheckInService late;

    public StayController(StayService stays, InspectionService inspections, CheckoutReviewService reviews,
                          RoomAssetService assets, LateCheckInService late) {
        this.late = late;
        this.assets = assets;
        this.reviews = reviews;
        this.stays = stays;
        this.inspections = inspections;
    }

    @GetMapping("/front-desk")
    List<StayService.BookingView> frontDesk(@RequestParam(required = false) String q) {
        return stays.frontDesk(q);
    }

    @GetMapping("/bookings/{id}")
    StayService.BookingView booking(@PathVariable long id) {
        return stays.get(id);
    }

    /** The lines of this booking's record; with {@code bedSpaceId}, of the bed it is about to move to. */
    @GetMapping("/bookings/{id}/inspection-items")
    @PreAuthorize("hasAnyRole('DORM_STAFF', 'DORM_MANAGER')")
    List<AssetViews.RecordItem> inspectionItems(@PathVariable long id, @RequestParam(required = false) Long bedSpaceId) {
        StayService.BookingView booking = stays.get(id);
        return assets.recordItems(bedSpaceId == null ? booking.bedSpaceId() : bedSpaceId);
    }

    @PostMapping("/bookings/{id}/check-in")
    @PreAuthorize("hasAnyRole('DORM_STAFF', 'DORM_MANAGER')")
    StayService.BookingView checkIn(@PathVariable long id, @Valid @RequestBody InspectionService.RecordInput r) {
        return stays.checkIn(id, r);
    }

    @PostMapping("/bookings/{id}/check-out")
    @PreAuthorize("hasAnyRole('DORM_STAFF', 'DORM_MANAGER')")
    StayService.Settlement checkOut(@PathVariable long id, @Valid @RequestBody StayService.CheckOutInput r) {
        return reviews.staffCheckOut(id, r);
    }

    @PostMapping("/bookings/{id}/check-out/preview")
    @PreAuthorize("hasAnyRole('DORM_STAFF', 'DORM_MANAGER')")
    StayService.Settlement previewCheckOut(@PathVariable long id, @Valid @RequestBody StayService.CheckOutInput r) {
        return reviews.previewStaffCheckOut(id, r);
    }

    @PostMapping("/bookings/{id}/transfer")
    @PreAuthorize("hasRole('DORM_MANAGER')")
    StayService.TransferResult transfer(@PathVariable long id, @Valid @RequestBody StayService.TransferInput r) {
        return stays.transfer(id, r);
    }

    @GetMapping("/bookings/{id}/transfer-targets")
    @PreAuthorize("hasRole('DORM_MANAGER')")
    List<StayService.TransferTarget> transferTargets(@PathVariable long id) {
        return stays.transferTargets(id);
    }

    @GetMapping("/terms/{id}/bookings")
    List<StayService.BookingView> termBookings(@PathVariable long id, @RequestParam(required = false) String status) {
        return stays.termBookings(id, status);
    }

    @GetMapping("/upcoming-no-shows")
    List<LateCheckInService.UpcomingNoShow> upcomingNoShows() {
        return late.upcomingNoShows();
    }

    @GetMapping("/forced-checkouts")
    List<StayService.BookingView> forcedCheckouts() {
        return stays.forcedCheckouts();
    }

    @GetMapping("/bookings/{id}/inspections")
    List<InspectionService.RecordView> inspections(@PathVariable long id) {
        stays.get(id);
        return inspections.forBooking(id);
    }
}
