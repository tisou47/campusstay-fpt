package vn.edu.fpt.campusstay.forecast;

import vn.edu.fpt.campusstay.common.Gender;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * The forecast page (GET /forecast). Rates are percents, 0 to 100. Null means not known, never 0.
 * {@code term} null: no term ahead. {@code history} is oldest first.
 */
public record ForecastView(Term term, int termsUsed, Confidence confidence, Integer residents, Integer beds, Double rate,
                           Double rateLow, Double rateHigh, Double renewalRate, Integer renewals, Integer fresh,
                           Double latePercent, BigDecimal roomFee, List<String> missingPrices, Phase renewalPhase,
                           Phase newPhase, Rule renewalRule, Rule freshRule, List<Room> rooms, List<History> history,
                           List<Check> checks, Double averageError) {

    public enum Confidence { LOW, MEDIUM }

    public enum Phase { BEFORE, OPEN, CLOSED }

    public enum RuleKind { SAME_SEASON, AVERAGE, TOTAL_ONLY }

    public record Term(long id, String name, LocalDate startDate) {}

    /** Which past terms gave the figure, by name. */
    public record Rule(RuleKind kind, List<String> terms) {}

    /** {@code residents} is capped at {@code beds}; {@code shortBy} is what did not fit. */
    public record Room(long roomTypeId, String roomTypeName, Gender gender, int beds, int residents, int shortBy, int paid,
                       BigDecimal price) {}

    public record History(String name, boolean manual, String source, boolean bedsKnown, int beds, int residents,
                          Integer renewals, Double rate, Double renewalRate, Double latePercent) {}

    public record Check(String term, double predicted, double actual, double diff) {}
}
