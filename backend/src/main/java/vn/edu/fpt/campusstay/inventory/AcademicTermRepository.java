package vn.edu.fpt.campusstay.inventory;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface AcademicTermRepository extends JpaRepository<AcademicTerm, Long> {

    Optional<AcademicTerm> findBySeasonAndYear(Season season, int year);

    boolean existsBySeasonAndYear(Season season, int year);

    /** Inclusive date ranges [start, end] that intersect, other than the term itself. */
    @Query("select t.code from AcademicTerm t where t.id <> :selfId and t.startDate <= :end and t.endDate >= :start")
    List<String> findOverlapping(long selfId, LocalDate start, LocalDate end);
}
