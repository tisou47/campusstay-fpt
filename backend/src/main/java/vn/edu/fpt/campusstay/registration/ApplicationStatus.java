package vn.edu.fpt.campusstay.registration;

import java.util.Set;

public enum ApplicationStatus {
    PENDING_PAYMENT, PAID_WAITING_ALLOCATION, ALLOCATED, LATE_PAYMENT_HOLD, EXPIRED, CANCELLED;

    /** Statuses that block a second application in the same term (same set as ux_applications_student_term). */
    static final Set<ApplicationStatus> ACTIVE = Set.of(PENDING_PAYMENT, PAID_WAITING_ALLOCATION, ALLOCATED, LATE_PAYMENT_HOLD);
}
