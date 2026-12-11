package vn.edu.fpt.campusstay.selfservice;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.operations.StayService;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Slice 14 spec 3.5 and 4: the manager's changes to a check-out's damage charges, and disputes. Every write locks the
 * leaver's booking first.
 */
@Service
public class DisputeService {

    public record ShareInput(@NotNull Long bookingId, @NotNull @PositiveOrZero @Digits(integer = 12, fraction = 0) BigDecimal amount) {}

    public record SplitInput(@NotNull List<@Valid @NotNull ShareInput> shares, @NotBlank @Size(max = 500) String reason) {}

    private final StayService stays;
    private final DamageChargeService charges;
    private final CheckoutReviewService reviews;
    private final NotificationService notifications;
    private final AuditService audit;

    public DisputeService(StayService stays, DamageChargeService charges, CheckoutReviewService reviews,
                          NotificationService notifications, AuditService audit) {
        this.stays = stays;
        this.charges = charges;
        this.reviews = reviews;
        this.notifications = notifications;
        this.audit = audit;
    }

    /**
     * Spec 3.5, plan ruling 7: a PENDING charge split again among those who already have a share; the total may only
     * shrink (a partial waiver). The leaver gets the statement again with a fresh deadline.
     */
    @Transactional
    public DamageChargeService.ChargeView editSplit(long leaverBookingId, long chargeId, SplitInput in) {
        StayService.Locked b = stays.lock(leaverBookingId);
        StayService.requireStatus(b, "CHECKOUT_REVIEW");
        DamageChargeService.ChargeView c = charge(leaverBookingId, chargeId);
        if (!c.status().equals("PENDING")) {
            throw new BusinessException(HttpStatus.CONFLICT, "INVALID_STATE",
                    "Khoản này đang khiếu nại hoặc đã chốt, không sửa cách chia được");
        }
        Map<Long, BigDecimal> before = new LinkedHashMap<>();
        Map<Long, Long> studentOf = new LinkedHashMap<>();
        c.shares().forEach(s -> {
            before.put(s.bookingId(), s.amount());
            studentOf.put(s.bookingId(), s.studentId());
        });
        Map<Long, BigDecimal> after = new LinkedHashMap<>(before);
        for (ShareInput s : in.shares()) {
            if (!before.containsKey(s.bookingId())) {
                throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "VALIDATION_ERROR",
                        "Chỉ chia giữa những người đã có phần", Map.of("bookingId", s.bookingId()));
            }
            after.put(s.bookingId(), s.amount());
        }
        if (after.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add).compareTo(c.total()) > 0) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "SHARES_EXCEED_TOTAL",
                    "Tổng các phần vượt quá tiền bồi thường " + CheckoutReviewService.vnd(c.total()) + " ₫");
        }
        charges.setShares(chargeId, after);
        String reason = in.reason().trim();
        reviews.resend(b, "Quản lý đã sửa cách chia bồi thường " + c.itemName() + ": " + reason);
        after.forEach((booking, amount) -> {
            if (booking != b.id() && amount.compareTo(before.get(booking)) != 0) {
                notifications.notify(studentOf.get(booking), "Cách chia bồi thường đã thay đổi",
                        "Phần bồi thường " + c.itemName() + " của bạn đổi từ " + CheckoutReviewService.vnd(before.get(booking))
                                + " ₫ thành " + CheckoutReviewService.vnd(amount) + " ₫. Lý do: " + reason + ".");
            }
        });
        audit.record("DAMAGE_SPLIT_EDIT", AuditTarget.booking(leaverBookingId), Map.of("chargeId", chargeId, "shares", before),
                Map.of("chargeId", chargeId, "shares", after), reason);
        return charge(leaverBookingId, chargeId);
    }

    private DamageChargeService.ChargeView charge(long leaverBookingId, long chargeId) {
        return charges.charges(leaverBookingId).stream().filter(x -> x.id() == chargeId).findFirst()
                .orElseThrow(BusinessException::notFound);
    }
}
