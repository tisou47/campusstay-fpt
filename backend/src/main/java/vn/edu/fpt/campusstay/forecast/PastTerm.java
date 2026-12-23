package vn.edu.fpt.campusstay.forecast;

import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.inventory.Season;

import java.util.Map;

/**
 * What one past term had, per room type and gender. {@code manual}: entered by hand (from before the system), with its
 * {@code source}. {@code bedsKnown} false: a term closed before beds were snapshotted, so today's beds stand in.
 * {@code latePercent} null: unknown.
 */
public record PastTerm(String name, Season season, int year, boolean manual, String source, boolean bedsKnown,
                       Double latePercent, Map<Cell, Figures> cells) {

    public record Cell(long roomTypeId, Gender gender) {}

    /** {@code renewals} null: unknown, which is not 0. */
    public record Figures(int beds, int residents, Integer renewals) {}
}
