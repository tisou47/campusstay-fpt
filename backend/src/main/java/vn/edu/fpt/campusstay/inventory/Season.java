package vn.edu.fpt.campusstay.inventory;

/** Declaration order is the order within a year: Spring < Summer < Fall. */
public enum Season {
    SPRING, SUMMER, FALL;

    /** Machine code, e.g. FALL_2026. */
    public String code(int year) {
        return name() + "_" + year;
    }

    /** Default display name, e.g. Fall2026. */
    public String displayName(int year) {
        return name().charAt(0) + name().substring(1).toLowerCase(java.util.Locale.ROOT) + year;
    }
}
