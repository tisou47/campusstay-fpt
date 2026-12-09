package vn.edu.fpt.campusstay.inventory;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface BedSpaceRepository extends JpaRepository<BedSpace, Long> {
    List<BedSpace> findByRoomIdIn(Collection<Long> roomIds);
    List<BedSpace> findByRoomId(Long roomId);
}
