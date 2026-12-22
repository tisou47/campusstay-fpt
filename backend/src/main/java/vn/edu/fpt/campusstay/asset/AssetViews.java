package vn.edu.fpt.campusstay.asset;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import vn.edu.fpt.campusstay.operations.InspectionService.Condition;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class AssetViews {

    private AssetViews() {}

    /** {@code bedLabel} null: shared by the room. {@code openRequest*}: the newest repair ticket still open on it. */
    public record AssetView(long id, String code, long roomId, String roomLabel, String bedLabel, long itemId, String itemCode,
                            String itemName, String category, String scope, String condition, Long openRequestId,
                            String openRequestCode, Instant createdAt) {}

    /** {@code sourceId}: the inspection record or repair ticket behind the change; null when done by hand. */
    public record AssetEvent(Instant at, String actorLabel, String kind, String fromCondition, String toCondition, String source,
                             Long sourceId, String note) {}

    /** One line of a record form: the catalog's words and price, and what the register says now. */
    public record RecordItem(long assetId, String code, String name, String category, String scope, BigDecimal damagePrice,
                             Condition condition) {}

    public record AddRequest(@NotNull Long itemId, Long bedSpaceId) {}

    public record ConditionRequest(@NotNull Condition condition, @NotBlank String reason) {}

    public record RemoveRequest(@NotBlank String reason) {}

    public record TypeItemsRequest(@NotNull List<@NotNull Long> itemIds) {}

    public record Applied(int added) {}
}
