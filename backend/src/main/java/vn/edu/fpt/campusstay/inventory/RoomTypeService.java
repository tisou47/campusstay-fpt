package vn.edu.fpt.campusstay.inventory;

import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.asset.RoomAssetService;
import vn.edu.fpt.campusstay.common.BusinessException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class RoomTypeService {

    public record RoomTypeView(long id, String code, String name, int capacity, boolean hasAirConditioner,
                               String description, BigDecimal elecQuotaKwhPerRoomTerm,
                               BigDecimal waterQuotaM3PerRoomTerm, boolean active, long roomCount) {
        static RoomTypeView of(RoomType t, long roomCount) {
            return new RoomTypeView(t.getId(), t.getCode(), t.getName(), t.getCapacity(), t.isHasAirConditioner(),
                    t.getDescription(), t.getElecQuotaKwhPerRoomTerm(), t.getWaterQuotaM3PerRoomTerm(), t.isActive(),
                    roomCount);
        }
    }

    private final RoomTypeRepository roomTypes;
    private final RoomRepository rooms;
    private final JdbcClient jdbc;
    private final RoomAssetService assets;

    public RoomTypeService(RoomTypeRepository roomTypes, RoomRepository rooms, JdbcClient jdbc, RoomAssetService assets) {
        this.roomTypes = roomTypes;
        this.rooms = rooms;
        this.jdbc = jdbc;
        this.assets = assets;
    }

    @Transactional(readOnly = true)
    public List<RoomTypeView> list() {
        Map<Long, Long> counts = rooms.countByRoomType().stream()
                .collect(Collectors.toMap(row -> (Long) row[0], row -> (Long) row[1]));
        return roomTypes.findAll(Sort.by("code")).stream()
                .map(t -> RoomTypeView.of(t, counts.getOrDefault(t.getId(), 0L))).toList();
    }

    @Transactional(readOnly = true)
    public RoomTypeView get(long id) {
        return view(find(id));
    }

    @Transactional
    public RoomTypeView create(RoomTypeController.RoomTypeRequest r) {
        checkCode(r.code(), -1L);
        RoomType t = roomTypes.saveAndFlush(new RoomType(r));
        assets.startType(t.getId(), t.isHasAirConditioner());
        return view(t);
    }

    @Transactional
    public RoomTypeView update(long id, RoomTypeController.RoomTypeRequest r) {
        RoomType t = find(id);
        checkCode(r.code(), id);
        if (r.capacity() != t.getCapacity()) {
            if (rooms.countByRoomTypeId(id) > 0) {
                throw new BusinessException(HttpStatus.CONFLICT, "CAPACITY_LOCKED",
                        "Loại phòng đã có phòng nên không đổi được sức chứa; hãy tạo loại mới rồi chuyển phòng sang");
            }
            t.setCapacity(r.capacity());
        }
        t.apply(r);
        return view(roomTypes.saveAndFlush(t));
    }

    @Transactional
    public void delete(long id) {
        RoomType t = find(id);
        boolean priced = jdbc.sql("SELECT EXISTS (SELECT 1 FROM term_room_prices WHERE room_type_id = ?)")
                .param(id).query(Boolean.class).single();
        if (rooms.countByRoomTypeId(id) > 0 || priced) {
            throw new BusinessException(HttpStatus.CONFLICT, "IN_USE",
                    "Loại phòng đang có phòng hoặc giá theo kỳ nên không xóa được; hãy chuyển sang vô hiệu hóa");
        }
        roomTypes.delete(t);
    }

    RoomType find(long id) {
        return roomTypes.findById(id).orElseThrow(BusinessException::notFound);
    }

    private RoomTypeView view(RoomType t) {
        return RoomTypeView.of(t, rooms.countByRoomTypeId(t.getId()));
    }

    private void checkCode(String code, Long selfId) {
        if (roomTypes.existsByCodeAndIdNot(code, selfId)) {
            throw new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_CODE", "Mã " + code + " đã được dùng");
        }
    }
}
