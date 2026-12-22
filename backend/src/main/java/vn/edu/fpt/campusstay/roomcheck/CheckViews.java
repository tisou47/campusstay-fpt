package vn.edu.fpt.campusstay.roomcheck;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

/** What the room-check endpoints read and return (spec 2026-12-23-kiem-tra-phong §5.3). */
public final class CheckViews {
    private CheckViews() {}

    public enum Scope { ALL, OCCUPIED, EMPTY }

    public enum Repeat { ONCE, WEEKLY, MONTHLY, TERMLY }

    /** {@code nextOn} is null when the schedule is done, or waits for a term after this one. */
    public record ScheduleView(long id, String name, long buildingId, String buildingCode, String scope, String repeat,
                               LocalDate firstOn, LocalDate nextOn, int days, String status, Long openRunId, String openRunCode) {}

    /** {@code buildingId} is read only when creating. */
    public record ScheduleRequest(@NotNull String name, Long buildingId, @NotNull Scope scope, @NotNull Repeat repeat,
                                  @NotNull LocalDate startOn, @NotNull @Min(1) @Max(30) Integer days) {}

    public record ResumeRequest(LocalDate startOn) {}
}
