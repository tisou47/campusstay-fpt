package vn.edu.fpt.campusstay.roomchange;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import vn.edu.fpt.campusstay.operations.InspectionService;
import vn.edu.fpt.campusstay.operations.StayService;

import java.time.Instant;
import java.util.List;

/** What the room-change endpoints read and return (spec 2026-12-22 doi-phong §5.3). */
public final class RoomChangeViews {
    private RoomChangeViews() {}

    /** The beds are those held when the request was sent. */
    public record RequestView(long id, String code, String kind, String status, String studentCode, String studentName,
                              String bedLabel, String roomTypeName, String partnerCode, String partnerName,
                              String partnerBedLabel, Long wantedRoomTypeId, String wantedRoomTypeName, String reason,
                              Instant respondBy, String decisionNote, Instant createdAt, Instant decidedAt) {

        /** For the sender until the invited student agrees: only the code they typed, not whose room it is. */
        RequestView withoutPartner() {
            return new RequestView(id, code, kind, status, studentCode, studentName, bedLabel, roomTypeName, partnerCode, null,
                    null, wantedRoomTypeId, wantedRoomTypeName, reason, respondBy, decisionNote, createdAt, decidedAt);
        }
    }

    /** {@code incoming}: the caller was invited; {@code actions}: a subset of CANCEL, ACCEPT, DECLINE. */
    public record StudentItem(RequestView request, boolean incoming, List<String> actions) {}

    public record Options(boolean canSend, String blockedReason, List<StayService.TypeDiff> roomTypes) {}

    public record SendRequest(@NotNull @Pattern(regexp = "MOVE|SWAP") String kind, @NotBlank @Size(max = 500) String reason,
                              Long wantedRoomTypeId, @Size(max = 20) String partnerStudentCode) {}

    /** {@code bookingId}: the sender's stay; {@code targets}: the beds a waiting MOVE may be given, empty otherwise. */
    public record AdminDetail(RequestView request, long bookingId, List<StayService.TransferTarget> targets) {}

    /**
     * All for a MOVE; a SWAP ignores them. The bed and {@code oldRoom}, the record of the room being left, are required;
     * {@code inspection} is the check-in record at the new bed.
     */
    public record ApproveInput(Long bedSpaceId, @Valid InspectionService.RecordInput inspection,
                               @Valid InspectionService.RecordInput oldRoom) {}

    public record RejectInput(@NotBlank @Size(max = 500) String note) {}
}
