package vn.edu.fpt.campusstay.jobs;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * What one {@link JobRunner#tick} did (spec slice 5 §4). {@code from}: business time before a demo advance (equal to
 * {@code to} otherwise). {@code skipped}: another tick held the lock. Only changes and warnings become items.
 */
public record JobReport(Instant from, Instant to, boolean skipped, List<Item> items) {

    /** {@code date}: the day a daily job ran for; null for an instant job. */
    public record Item(String job, LocalDate date, String summary) {}
}
