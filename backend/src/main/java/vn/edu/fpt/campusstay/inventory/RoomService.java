package vn.edu.fpt.campusstay.inventory;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.asset.RoomAssetService;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.common.PageResult;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

@Service
public class RoomService {

    static final int MAX_BULK = 200;

    public record BedView(long id, String label, BedStatus status, String note) {
        static BedView of(BedSpace b) {
            return new BedView(b.getId(), b.getLabel(), b.getStatus(), b.getNote());
        }
    }

    public record RoomView(long id, long buildingId, String buildingCode, long roomTypeId, String roomTypeCode,
                           String roomTypeName, int floor, String roomNumber, String displayName, Gender gender,
                           RoomStatus status, String note, List<BedView> beds) {}

    public record Floor(int floor, List<RoomView> rooms) {}

    public record FloorPlan(long buildingId, String buildingCode, boolean buildingActive, long totalBeds,
                            long activeBeds, long maintenanceBeds, long staffOnlyBeds, List<Floor> floors) {}

    // Same order as RoomRepository.search; "101" < "102" < "1001": shorter numbers first, then alphabetical.
    private static final Comparator<Room> ROOM_ORDER = Comparator.comparing(Room::getBuildingId)
            .thenComparingInt(Room::getFloor)
            .thenComparingInt(r -> r.getRoomNumber().length()).thenComparing(Room::getRoomNumber);

    private final RoomRepository rooms;
    private final BedSpaceRepository beds;
    private final BuildingService buildings;
    private final RoomTypeService roomTypes;
    private final BuildingRepository buildingRepo;
    private final RoomTypeRepository roomTypeRepo;
    private final InventoryUsage usage;
    private final RoomAssetService assets;

    public RoomService(RoomRepository rooms, BedSpaceRepository beds, BuildingService buildings,
                       RoomTypeService roomTypes, BuildingRepository buildingRepo, RoomTypeRepository roomTypeRepo,
                       InventoryUsage usage, RoomAssetService assets) {
        this.rooms = rooms;
        this.beds = beds;
        this.buildings = buildings;
        this.roomTypes = roomTypes;
        this.buildingRepo = buildingRepo;
        this.roomTypeRepo = roomTypeRepo;
        this.usage = usage;
        this.assets = assets;
    }

    @Transactional(readOnly = true)
    public PageResult<RoomView> search(Long buildingId, Integer floor, Long roomTypeId, Gender gender,
                                       RoomStatus status, int page, int size) {
        Page<Room> found = rooms.search(buildingId, floor, roomTypeId, gender, status,
                PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 500)));
        List<RoomView> views = views(found.getContent());
        return new PageResult<>(views, found.getTotalElements(), found.getNumber(), found.getSize());
    }

    @Transactional(readOnly = true)
    public RoomView get(long id) {
        return views(List.of(find(id))).getFirst();
    }

    @Transactional
    public RoomView create(RoomController.CreateRoomRequest r) {
        buildings.find(r.buildingId());
        RoomType type = roomTypes.find(r.roomTypeId());
        List<String> taken = rooms.findExistingNumbers(r.buildingId(), List.of(r.roomNumber()));
        if (!taken.isEmpty()) {
            throw duplicate(taken);
        }
        Room room = rooms.save(new Room(r.buildingId(), type.getId(), r.floor(), r.roomNumber(), r.gender(),
                r.status(), r.note()));
        addBeds(room.getId(), 1, type.getCapacity());
        beds.flush();
        assets.fill(List.of(room.getId()), "Tạo phòng");
        return get(room.getId());
    }

    @Transactional
    public int bulkCreate(RoomController.BulkRoomRequest r) {
        if (r.from() > r.to() || r.to() - r.from() >= MAX_BULK) { // from ≥ 0, so no overflow
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_RANGE",
                    "Khoảng số phòng không hợp lệ: số đầu phải ≤ số cuối và tối đa " + MAX_BULK + " phòng mỗi lần");
        }
        buildings.find(r.buildingId());
        RoomType type = roomTypes.find(r.roomTypeId());
        String prefix = r.prefix() == null ? "" : r.prefix();
        List<String> numbers = IntStream.rangeClosed(r.from(), r.to()).mapToObj(i -> prefix + i).toList();
        if (numbers.stream().anyMatch(n -> n.length() > 20)) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_RANGE", "Số phòng dài quá 20 ký tự");
        }
        List<String> taken = rooms.findExistingNumbers(r.buildingId(), numbers);
        if (!taken.isEmpty()) {
            throw duplicate(taken);
        }
        List<Room> created = rooms.saveAll(numbers.stream()
                .map(n -> new Room(r.buildingId(), type.getId(), r.floor(), n, r.gender(), RoomStatus.ACTIVE, null))
                .toList());
        created.forEach(room -> addBeds(room.getId(), 1, type.getCapacity()));
        beds.flush();
        assets.fill(created.stream().map(Room::getId).toList(), "Tạo phòng");
        return created.size();
    }

    @Transactional
    public RoomView update(long id, RoomController.UpdateRoomRequest r) {
        Room room = find(id);
        RoomType type = roomTypes.find(r.roomTypeId());
        if (rooms.existsByBuildingIdAndRoomNumberAndIdNot(room.getBuildingId(), r.roomNumber(), id)) {
            throw duplicate(List.of(r.roomNumber()));
        }
        if ((r.gender() != room.getGender() || type.getId() != room.getRoomTypeId().longValue()) && usage.roomOccupied(id)) {
            throw new BusinessException(HttpStatus.CONFLICT, "IN_USE",
                    "Phòng đang có sinh viên ở trong kỳ đang mở hoặc đang diễn ra nên không đổi được giới tính hay loại phòng");
        }
        // Otherwise an edited note would bring back what the manager took out of the room.
        boolean refill = type.getId() != room.getRoomTypeId().longValue() || beds.findByRoomId(id).size() < type.getCapacity();
        resizeBeds(id, type.getCapacity());
        room.update(type.getId(), r.floor(), r.roomNumber(), r.gender(), r.status(), r.note());
        rooms.saveAndFlush(room);
        if (refill) {
            assets.fill(List.of(id), "Đổi loại phòng");
        }
        return get(id);
    }

    @Transactional
    public void delete(long id) {
        Room room = find(id);
        List<Long> bedIds = beds.findByRoomId(id).stream().map(BedSpace::getId).toList();
        if (!usage.referencedBedIds(bedIds).isEmpty()) {
            throw new BusinessException(HttpStatus.CONFLICT, "IN_USE",
                    "Phòng có giường đang được sử dụng nên không xóa được; hãy chuyển phòng sang ngừng hoạt động");
        }
        rooms.delete(room); // beds go with it (ON DELETE CASCADE)
    }

    @Transactional
    public BedView updateBed(long id, RoomController.BedRequest r) {
        BedSpace bed = beds.findById(id).orElseThrow(BusinessException::notFound);
        bed.update(r.status(), r.note());
        return BedView.of(beds.saveAndFlush(bed));
    }

    @Transactional(readOnly = true)
    public FloorPlan floorPlan(long buildingId) {
        Building building = buildings.find(buildingId);
        List<RoomView> views = views(rooms.findByBuildingId(buildingId));
        Map<Integer, List<RoomView>> byFloor = views.stream()
                .collect(Collectors.groupingBy(RoomView::floor, TreeMap::new, Collectors.toList()));
        List<BedView> all = views.stream().flatMap(v -> v.beds().stream()).toList();
        return new FloorPlan(building.getId(), building.getCode(), building.isActive(), all.size(),
                count(all, BedStatus.ACTIVE), count(all, BedStatus.MAINTENANCE), count(all, BedStatus.STAFF_ONLY),
                byFloor.entrySet().stream().map(e -> new Floor(e.getKey(), e.getValue())).toList());
    }

    private static long count(List<BedView> all, BedStatus status) {
        return all.stream().filter(b -> b.status() == status).count();
    }

    /** Keeps bed count equal to capacity: adds the next labels, or removes the highest-numbered beds. */
    private void resizeBeds(long roomId, int capacity) {
        List<BedSpace> current = new ArrayList<>(beds.findByRoomId(roomId));
        current.sort(Comparator.comparingInt(BedSpace::number));
        if (capacity > current.size()) {
            int next = current.isEmpty() ? 1 : current.getLast().number() + 1;
            addBeds(roomId, next, capacity - current.size());
        } else if (capacity < current.size()) {
            List<BedSpace> removed = current.subList(capacity, current.size());
            Set<Long> inUse = usage.referencedBedIds(removed.stream().map(BedSpace::getId).toList());
            if (!inUse.isEmpty()) {
                throw new BusinessException(HttpStatus.CONFLICT, "IN_USE",
                        "Không giảm được sức chứa vì các giường cần bỏ đang được sử dụng");
            }
            beds.deleteAll(removed);
            beds.flush();
        }
    }

    private void addBeds(long roomId, int firstNumber, int count) {
        beds.saveAll(IntStream.range(firstNumber, firstNumber + count).mapToObj(n -> new BedSpace(roomId, n)).toList());
    }

    private List<RoomView> views(Collection<Room> list) {
        if (list.isEmpty()) {
            return List.of();
        }
        Map<Long, Building> bs = buildingRepo.findAllById(list.stream().map(Room::getBuildingId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Building::getId, Function.identity()));
        Map<Long, RoomType> ts = roomTypeRepo.findAllById(list.stream().map(Room::getRoomTypeId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(RoomType::getId, Function.identity()));
        Map<Long, List<BedView>> bedsByRoom = beds.findByRoomIdIn(list.stream().map(Room::getId).toList()).stream()
                .sorted(Comparator.comparingInt(BedSpace::number))
                .collect(Collectors.groupingBy(BedSpace::getRoomId, Collectors.mapping(BedView::of, Collectors.toList())));
        return list.stream().sorted(ROOM_ORDER).map(r -> {
            Building b = bs.get(r.getBuildingId());
            RoomType t = ts.get(r.getRoomTypeId());
            return new RoomView(r.getId(), b.getId(), b.getCode(), t.getId(), t.getCode(), t.getName(), r.getFloor(),
                    r.getRoomNumber(), b.getCode() + "-" + r.getRoomNumber(), r.getGender(), r.getStatus(), r.getNote(),
                    bedsByRoom.getOrDefault(r.getId(), List.of()));
        }).toList();
    }

    private Room find(long id) {
        return rooms.findById(id).orElseThrow(BusinessException::notFound);
    }

    private static BusinessException duplicate(List<String> numbers) {
        List<String> sorted = numbers.stream().sorted().toList();
        return new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_ROOM_NUMBER",
                "Số phòng đã tồn tại trong tòa: " + String.join(", ", sorted), Map.of("roomNumbers", sorted));
    }
}
