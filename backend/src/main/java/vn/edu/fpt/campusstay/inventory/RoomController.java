package vn.edu.fpt.campusstay.inventory;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.common.PageResult;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin")
public class RoomController {

    static final String ROOM_NUMBER = "^[A-Za-z0-9_-]{1,20}$";

    public record CreateRoomRequest(
            @NotNull Long buildingId,
            @NotNull Long roomTypeId,
            @NotNull @Min(0) @Max(50) Integer floor,
            @NotBlank @Pattern(regexp = ROOM_NUMBER, message = "Số phòng chỉ gồm chữ, số, _ và -") String roomNumber,
            @NotNull Gender gender,
            RoomStatus status,
            String note) {}

    public record UpdateRoomRequest(
            @NotNull Long roomTypeId,
            @NotNull @Min(0) @Max(50) Integer floor,
            @NotBlank @Pattern(regexp = ROOM_NUMBER, message = "Số phòng chỉ gồm chữ, số, _ và -") String roomNumber,
            @NotNull Gender gender,
            RoomStatus status,
            String note) {}

    public record BulkRoomRequest(
            @NotNull Long buildingId,
            @NotNull @Min(0) @Max(50) Integer floor,
            @NotNull @Min(0) Integer from,
            @NotNull @Min(0) Integer to,
            @NotNull Long roomTypeId,
            @NotNull Gender gender,
            @Size(max = 10) @Pattern(regexp = "^[A-Za-z0-9_-]*$", message = "Tiền tố chỉ gồm chữ, số, _ và -")
            String prefix) {}

    public record BedRequest(@NotNull BedStatus status, String note) {}

    private final RoomService service;

    public RoomController(RoomService service) {
        this.service = service;
    }

    @GetMapping("/rooms")
    PageResult<RoomService.RoomView> list(@RequestParam(required = false) Long buildingId,
                                          @RequestParam(required = false) Integer floor,
                                          @RequestParam(required = false) Long roomTypeId,
                                          @RequestParam(required = false) Gender gender,
                                          @RequestParam(required = false) RoomStatus status,
                                          @RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "50") int size) {
        return service.search(buildingId, floor, roomTypeId, gender, status, page, size);
    }

    @GetMapping("/rooms/{id}")
    RoomService.RoomView get(@PathVariable long id) {
        return service.get(id);
    }

    @PostMapping("/rooms")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('DORM_MANAGER')")
    RoomService.RoomView create(@Valid @RequestBody CreateRoomRequest request) {
        return service.create(request);
    }

    @PostMapping("/rooms/bulk")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('DORM_MANAGER')")
    Map<String, Integer> bulk(@Valid @RequestBody BulkRoomRequest request) {
        return Map.of("created", service.bulkCreate(request));
    }

    @PutMapping("/rooms/{id}")
    @PreAuthorize("hasRole('DORM_MANAGER')")
    RoomService.RoomView update(@PathVariable long id, @Valid @RequestBody UpdateRoomRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/rooms/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('DORM_MANAGER')")
    void delete(@PathVariable long id) {
        service.delete(id);
    }

    @PatchMapping("/beds/{id}")
    @PreAuthorize("hasRole('DORM_MANAGER')")
    RoomService.BedView updateBed(@PathVariable long id, @Valid @RequestBody BedRequest request) {
        return service.updateBed(id, request);
    }

    @GetMapping("/buildings/{id}/floor-plan")
    RoomService.FloorPlan floorPlan(@PathVariable long id) {
        return service.floorPlan(id);
    }
}
