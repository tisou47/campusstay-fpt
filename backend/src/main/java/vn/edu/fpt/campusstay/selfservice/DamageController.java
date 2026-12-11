package vn.edu.fpt.campusstay.selfservice;

import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.operations.StayService;

import java.util.List;

/** Slice 14: a check-out's damage charges (any staff reads), the manager's split edits and dispute decisions. */
@RestController
@RequestMapping("/api/v1/admin/bookings/{id}")
public class DamageController {

    private final DamageChargeService charges;
    private final DisputeService disputes;

    public DamageController(DamageChargeService charges, DisputeService disputes) {
        this.charges = charges;
        this.disputes = disputes;
    }

    @GetMapping("/damage-charges")
    @Transactional(readOnly = true)
    public List<DamageChargeService.ChargeView> list(@PathVariable long id) {
        return charges.charges(id);
    }

    @PutMapping("/damage-charges/{chargeId}/shares")
    @PreAuthorize("hasRole('DORM_MANAGER')")
    public DamageChargeService.ChargeView editSplit(@PathVariable long id, @PathVariable long chargeId,
                                                    @Valid @RequestBody DisputeService.SplitInput in) {
        return disputes.editSplit(id, chargeId, in);
    }

    @GetMapping("/dispute")
    public DisputeService.DisputeDetail dispute(@PathVariable long id) {
        return disputes.detail(id);
    }

    @PostMapping("/dispute/decision")
    @PreAuthorize("hasRole('DORM_MANAGER')")
    public StayService.Settlement decide(@PathVariable long id, @Valid @RequestBody DisputeService.DecisionInput in) {
        return disputes.decide(id, in);
    }
}
