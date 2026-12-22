package vn.edu.fpt.campusstay.inventory;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface BuildingRepository extends JpaRepository<Building, Long> {
    boolean existsByCodeAndIdNot(String code, Long id);

    @Query(value = "SELECT EXISTS (SELECT 1 FROM announcement_buildings WHERE building_id = ?1)", nativeQuery = true)
    boolean namedInAnnouncement(long id);

    @Query(value = "SELECT EXISTS (SELECT 1 FROM family_day_buildings WHERE building_id = ?1)", nativeQuery = true)
    boolean namedInFamilyDay(long id);
}
