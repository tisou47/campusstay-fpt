package vn.edu.fpt.campusstay.maintenance;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** What the maintenance endpoints read and return (spec 2026-12-22 §4.3). */
public final class MaintenanceViews {
    private MaintenanceViews() {}

    /** A ticket opened by a room check has no {@code reporterCode}; the name is never null, app 1.3.0 relies on it. */
    public record RequestView(long id, String code, long roomId, String roomLabel, long buildingId, String category,
                              String urgency, String status, String description, Long assigneeId, String assigneeEmail,
                              String reporterCode, String reporterName, Instant createdAt, Instant resolvedAt,
                              Instant confirmBy, Long assetId, String assetCode, String assetName,
                              String checkRunCode) {}

    /** {@code actorLabel}: the staff member's email, the student's name, or "Hệ thống" for a job. */
    public record EventView(Instant at, String actorLabel, String kind, String note) {}

    /** {@code actions}: what the caller may do now, a subset of CANCEL, CONFIRM, REOPEN, TAKE, ASSIGN, NOTE, RESOLVE. */
    public record RequestDetail(RequestView request, boolean staffMayEnter, List<String> photoIds,
                                List<EventView> events, List<String> actions) {}

    public record CreateRequest(@NotBlank @Pattern(regexp = "ELECTRICAL|PLUMBING|FURNITURE|OTHER") String category,
                                @NotBlank @Size(max = 2000) String description,
                                @NotBlank @Pattern(regexp = "NORMAL|URGENT") String urgency,
                                boolean staffMayEnter,
                                @Size(max = 5) List<@NotNull UUID> photoIds,
                                Long assetId) {}

    /** A thing the student may report as broken: of their bed, or shared by the room. {@code requestCategory}: the type it suggests. */
    public record MyAsset(long id, String code, String name, String scope, String condition, String requestCategory) {}
}
