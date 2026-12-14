package vn.edu.fpt.campusstay.inventory;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import vn.edu.fpt.campusstay.common.Gender;

import java.util.Collection;
import java.util.List;
import java.util.Locale;

public interface RoomRepository extends JpaRepository<Room, Long> {

    boolean existsByBuildingId(Long buildingId);

    long countByRoomTypeId(Long roomTypeId);

    List<Room> findByBuildingId(Long buildingId);

    @Query("select r.roomNumber from Room r where r.buildingId = :buildingId and lower(r.roomNumber) in :lowered")
    List<String> findExistingLowered(Long buildingId, Collection<String> lowered);

    /** Room numbers already in the building, ignoring case (lát 26 dòng 2). */
    default List<String> findExistingNumbers(Long buildingId, Collection<String> numbers) {
        return findExistingLowered(buildingId, numbers.stream().map(n -> n.toLowerCase(Locale.ROOT)).toList());
    }

    @Query("select count(r) > 0 from Room r where r.buildingId = :buildingId and lower(r.roomNumber) = lower(:roomNumber) and r.id <> :id")
    boolean existsByBuildingIdAndRoomNumberAndIdNot(Long buildingId, String roomNumber, Long id);

    @Query("select r.roomTypeId, count(r) from Room r group by r.roomTypeId")
    List<Object[]> countByRoomType();

    @Query("""
            select r from Room r
            where (:buildingId is null or r.buildingId = :buildingId)
              and (:floor is null or r.floor = :floor)
              and (:roomTypeId is null or r.roomTypeId = :roomTypeId)
              and (:gender is null or r.gender = :gender)
              and (:status is null or r.status = :status)
            order by r.buildingId, r.floor, length(r.roomNumber), r.roomNumber""")
    Page<Room> search(Long buildingId, Integer floor, Long roomTypeId, Gender gender, RoomStatus status, Pageable page);
}
