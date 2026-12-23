package vn.edu.fpt.campusstay.audit;

import java.util.UUID;

/** What an audit row is about. */
public record AuditTarget(String type, String id) {

    public static AuditTarget booking(long id) {
        return new AuditTarget("BOOKING", String.valueOf(id));
    }

    public static AuditTarget room(long id) {
        return new AuditTarget("ROOM", String.valueOf(id));
    }

    public static AuditTarget refund(long id) {
        return new AuditTarget("REFUND", String.valueOf(id));
    }

    public static AuditTarget maintenance(long id) {
        return new AuditTarget("MAINTENANCE", String.valueOf(id));
    }

    public static AuditTarget roomChange(long id) {
        return new AuditTarget("ROOM_CHANGE", String.valueOf(id));
    }

    public static AuditTarget checkSchedule(long id) {
        return new AuditTarget("CHECK_SCHEDULE", String.valueOf(id));
    }

    public static AuditTarget checkRun(long id) {
        return new AuditTarget("CHECK_RUN", String.valueOf(id));
    }

    public static AuditTarget announcement(long id) {
        return new AuditTarget("ANNOUNCEMENT", String.valueOf(id));
    }

    public static AuditTarget familyDay(long id) {
        return new AuditTarget("FAMILY_DAY", String.valueOf(id));
    }

    public static AuditTarget setting(String key) {
        return new AuditTarget("SETTING", key);
    }

    public static AuditTarget student(long id) {
        return new AuditTarget("STUDENT", String.valueOf(id));
    }

    public static AuditTarget inspection(long id) {
        return new AuditTarget("INSPECTION", String.valueOf(id));
    }

    public static AuditTarget photo(UUID id) {
        return new AuditTarget("PHOTO", id.toString());
    }

    public static AuditTarget transaction(long id) {
        return new AuditTarget("TRANSACTION", String.valueOf(id));
    }

    public static AuditTarget roomType(long id) {
        return new AuditTarget("ROOM_TYPE", String.valueOf(id));
    }

    public static AuditTarget inspectionItem(long id) {
        return new AuditTarget("INSPECTION_ITEM", String.valueOf(id));
    }

    public static AuditTarget account(long id) {
        return new AuditTarget("ACCOUNT", String.valueOf(id));
    }

    public static AuditTarget invoice(long id) {
        return new AuditTarget("INVOICE", String.valueOf(id));
    }

    public static AuditTarget paymentReport(long id) {
        return new AuditTarget("PAYMENT_REPORT", String.valueOf(id));
    }

    public static AuditTarget reconciliation(long id) {
        return new AuditTarget("RECONCILIATION", String.valueOf(id));
    }

    public static AuditTarget lateCheckIn(long id) {
        return new AuditTarget("LATE_CHECKIN", String.valueOf(id));
    }

    public static AuditTarget term(long id) {
        return new AuditTarget("TERM", String.valueOf(id));
    }

    public static AuditTarget pastTerm(long id) {
        return new AuditTarget("PAST_TERM", String.valueOf(id));
    }
}
