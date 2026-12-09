package vn.edu.fpt.campusstay.inventory;

import org.springframework.data.jpa.repository.JpaRepository;

public interface RoomTypeRepository extends JpaRepository<RoomType, Long> {
    boolean existsByCodeAndIdNot(String code, Long id);
}
