package vn.edu.fpt.campusstay.asset;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.asset.AssetViews.AddRequest;
import vn.edu.fpt.campusstay.asset.AssetViews.Applied;
import vn.edu.fpt.campusstay.asset.AssetViews.AssetEvent;
import vn.edu.fpt.campusstay.asset.AssetViews.AssetView;
import vn.edu.fpt.campusstay.asset.AssetViews.ConditionRequest;
import vn.edu.fpt.campusstay.asset.AssetViews.RemoveRequest;
import vn.edu.fpt.campusstay.asset.AssetViews.TypeItemsRequest;
import vn.edu.fpt.campusstay.common.PageResult;
import vn.edu.fpt.campusstay.operations.InspectionService.Condition;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('DORM_MANAGER')")
public class AdminAssetController {

    private static final String STAFF = "hasAnyRole('DORM_STAFF', 'DORM_MANAGER')";

    private final RoomAssetService assets;

    public AdminAssetController(RoomAssetService assets) {
        this.assets = assets;
    }

    @GetMapping("/assets")
    @PreAuthorize(STAFF)
    PageResult<AssetView> search(@RequestParam(required = false) Long buildingId, @RequestParam(required = false) Long itemId,
                                 @RequestParam(required = false) Condition condition, @RequestParam(defaultValue = "0") int page,
                                 @RequestParam(defaultValue = "20") int size) {
        return assets.search(buildingId, itemId, condition, Math.max(page, 0), Math.clamp(size, 1, 100));
    }

    @GetMapping("/rooms/{id}/assets")
    @PreAuthorize(STAFF)
    List<AssetView> ofRoom(@PathVariable long id) {
        return assets.ofRoom(id);
    }

    @PostMapping("/rooms/{id}/assets")
    @ResponseStatus(HttpStatus.CREATED)
    AssetView add(@PathVariable long id, @Valid @RequestBody AddRequest body) {
        return assets.add(id, body.itemId(), body.bedSpaceId());
    }

    @PostMapping("/assets/{id}/condition")
    @PreAuthorize(STAFF)
    AssetView setCondition(@PathVariable long id, @Valid @RequestBody ConditionRequest body) {
        return assets.setCondition(id, body.condition(), body.reason());
    }

    @PostMapping("/assets/{id}/remove")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@PathVariable long id, @Valid @RequestBody RemoveRequest body) {
        assets.remove(id, body.reason());
    }

    @GetMapping("/assets/{id}/events")
    @PreAuthorize(STAFF)
    List<AssetEvent> events(@PathVariable long id) {
        return assets.events(id);
    }

    @GetMapping("/room-types/{id}/items")
    @PreAuthorize(STAFF)
    List<Long> typeItems(@PathVariable long id) {
        return assets.typeItems(id);
    }

    @PutMapping("/room-types/{id}/items")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void setTypeItems(@PathVariable long id, @Valid @RequestBody TypeItemsRequest body) {
        assets.setTypeItems(id, body.itemIds());
    }

    @PostMapping("/room-types/{id}/items/apply")
    Applied apply(@PathVariable long id) {
        return new Applied(assets.applyType(id));
    }
}
