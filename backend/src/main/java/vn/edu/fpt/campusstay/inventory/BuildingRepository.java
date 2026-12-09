package vn.edu.fpt.campusstay.inventory;

import org.springframework.data.jpa.repository.JpaRepository;

public interface BuildingRepository extends JpaRepository<Building, Long> {
    boolean existsByCodeAndIdNot(String code, Long id);
}
