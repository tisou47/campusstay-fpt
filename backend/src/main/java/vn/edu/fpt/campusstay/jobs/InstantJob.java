package vn.edu.fpt.campusstay.jobs;

import java.time.Instant;
import java.util.Optional;

/** Runs once per tick against the business instant; opens its own transactions. Empty: nothing changed. */
public interface InstantJob {

    String name();

    Optional<String> run(Instant now);
}
