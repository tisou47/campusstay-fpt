package vn.edu.fpt.campusstay.registration;

/** Booking statuses as SQL lists, for every query that filters on them (slice 13 plan, review table). */
public final class BookingStatuses {

    /** The booking holds its bed: nobody else may take it this term. */
    public static final String HOLDING_BED_SQL = "'ASSIGNED', 'CHECKED_IN', 'OVERSTAY', 'CHECKOUT_PENDING', 'CHECKOUT_REVIEW'";

    /** The student lives (or still counts as living) in the room. */
    public static final String STAYING_SQL = "'CHECKED_IN', 'OVERSTAY', 'CHECKOUT_PENDING', 'CHECKOUT_REVIEW'";

    private BookingStatuses() {}
}
