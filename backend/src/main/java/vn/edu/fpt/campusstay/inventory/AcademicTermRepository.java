package vn.edu.fpt.campusstay.inventory;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface AcademicTermRepository extends JpaRepository<AcademicTerm, Long> {

    Optional<AcademicTerm> findBySeasonAndYear(Season season, int year);

    /** Every change of a term queues here; registrations of round 2 take the row FOR SHARE. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from AcademicTerm t where t.id = :id")
    Optional<AcademicTerm> lockById(long id);

    boolean existsBySeasonAndYear(Season season, int year);

    /** Inclusive date ranges [start, end] that intersect, other than the term itself. */
    @Query("select t.code from AcademicTerm t where t.id <> :selfId and t.startDate <= :end and t.endDate >= :start")
    List<String> findOverlapping(long selfId, LocalDate start, LocalDate end);
}
