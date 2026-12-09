package vn.edu.fpt.campusstay.inventory;

/** Terms are ordered by (year, season); the previous term is derived, never stored. */
public final class TermOrder {

    public record Key(Season season, int year) {}

    private TermOrder() {}

    public static Key previous(Season season, int year) {
        return season == Season.SPRING
                ? new Key(Season.FALL, year - 1)
                : new Key(Season.values()[season.ordinal() - 1], year);
    }
}
