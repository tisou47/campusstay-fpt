package vn.edu.fpt.campusstay.jobs;

import java.time.LocalDate;
import java.util.List;

/**
 * Runs for each business day in turn, inside that day's transaction (which also records the day as done). Must only
 * change rows still in their source state, so running a day again changes nothing. Returns the report lines.
 */
public interface DailyJob {

    String name();

    List<String> run(LocalDate day);
}
