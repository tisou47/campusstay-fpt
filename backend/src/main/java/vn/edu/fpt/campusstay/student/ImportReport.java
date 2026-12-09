package vn.edu.fpt.campusstay.student;

import java.util.List;

/** Same shape for the preview (dryRun) and the real import. {@code row} is the row number in the file (header = 1). */
public record ImportReport(int total, int created, int updated, int unchanged, List<Issue> errors, List<Issue> warnings) {

    public record Issue(int row, String column, String value, String message) {}
}
