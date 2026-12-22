package vn.edu.fpt.campusstay.inventory;

import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.fpt.campusstay.common.BusinessException;

import java.util.List;

@Service
public class BuildingService {

    public record BuildingView(long id, String code, String name, String note, boolean active) {
        static BuildingView of(Building b) {
            return new BuildingView(b.getId(), b.getCode(), b.getName(), b.getNote(), b.isActive());
        }
    }

    private final BuildingRepository buildings;
    private final RoomRepository rooms;

    public BuildingService(BuildingRepository buildings, RoomRepository rooms) {
        this.buildings = buildings;
        this.rooms = rooms;
    }

    @Transactional(readOnly = true)
    public List<BuildingView> list() {
        return buildings.findAll(Sort.by("code")).stream().map(BuildingView::of).toList();
    }

    @Transactional(readOnly = true)
    public BuildingView get(long id) {
        return BuildingView.of(find(id));
    }

    @Transactional
    public BuildingView create(BuildingController.BuildingRequest r) {
        checkCode(r.code(), -1L);
        return BuildingView.of(buildings.save(new Building(r)));
    }

    @Transactional
    public BuildingView update(long id, BuildingController.BuildingRequest r) {
        Building b = find(id);
        checkCode(r.code(), id);
        b.apply(r);
        return BuildingView.of(buildings.saveAndFlush(b));
    }

    @Transactional
    public void delete(long id) {
        Building b = find(id);
        if (rooms.existsByBuildingId(id)) {
            throw new BusinessException(HttpStatus.CONFLICT, "IN_USE",
                    "Tòa nhà còn phòng nên không xóa được; hãy chuyển sang vô hiệu hóa");
        }
        if (buildings.namedInAnnouncement(id)) {
            throw new BusinessException(HttpStatus.CONFLICT, "IN_USE",
                    "Tòa nhà có trong bảng tin nên không xóa được; hãy chuyển sang vô hiệu hóa");
        }
        if (buildings.namedInFamilyDay(id)) {
            throw new BusinessException(HttpStatus.CONFLICT, "IN_USE",
                    "Tòa nhà có trong ngày gia đình nên không xóa được; hãy chuyển sang vô hiệu hóa");
        }
        buildings.delete(b);
    }

    Building find(long id) {
        return buildings.findById(id).orElseThrow(BusinessException::notFound);
    }

    private void checkCode(String code, Long selfId) {
        if (buildings.existsByCodeAndIdNot(code, selfId)) {
            throw new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_CODE", "Mã " + code + " đã được dùng");
        }
    }
}
