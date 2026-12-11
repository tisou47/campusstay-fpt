package vn.edu.fpt.campusstay.audit;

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

    public static AuditTarget setting(String key) {
        return new AuditTarget("SETTING", key);
    }

    public static AuditTarget student(long id) {
        return new AuditTarget("STUDENT", String.valueOf(id));
    }

    public static AuditTarget inspection(long id) {
        return new AuditTarget("INSPECTION", String.valueOf(id));
    }
}
