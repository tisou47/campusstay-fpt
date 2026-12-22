package vn.edu.fpt.campusstay.roomcheck;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import vn.edu.fpt.campusstay.operations.InspectionService.Condition;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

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

    public enum RunStatus { OPEN, SUBMITTED }

    /** {@code broken}: things found damaged or missing. {@code followUpOfCode}: the run whose left-over rooms this one gathers. */
    public record RunView(long id, String code, long scheduleId, String scheduleName, String buildingCode, LocalDate startsOn,
                          LocalDate dueOn, String status, boolean overdue, String followUpOfCode, int rooms, int done, int unreachable,
                          int broken) {}

    public record RoomLine(long roomId, String roomLabel, int floor, String status, int broken, Instant checkedAt, String checkedBy) {}

    public record RunDetail(RunView run, List<RoomLine> rooms) {}

    /**
     * One thing of the room. While the run is open {@code before} is what the register says now; in a submitted run it is
     * what the register said before this run first touched the thing.
     */
    public record Line(long assetId, String assetCode, String itemName, String bedLabel, Condition before, Condition condition,
                       String note, Long requestId, String requestCode) {}

    public record RoomForm(RoomLine room, List<Line> lines, String note, List<String> photoIds) {}

    /** {@code before}: the condition the form was loaded with. */
    public record Finding(@NotNull Long assetId, @NotNull Condition before, @NotNull Condition condition, @Size(max = 500) String note) {}

    /** {@code checkedAt}: the room's last save on screen; null when it had none. */
    public record SaveRequest(@NotNull List<@NotNull @Valid Finding> items, @Size(max = 500) String note, List<@NotNull UUID> photoIds,
                              Instant checkedAt) {}

    public record SubmitRequest(boolean confirmed) {}

    public record Submitted(RunView run, Long followUpId) {}
}
