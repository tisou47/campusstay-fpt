package vn.edu.fpt.campusstay.student;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface SurveyQuestionRepository extends JpaRepository<SurveyQuestion, Long> {

    List<SurveyQuestion> findAllByOrderBySortOrderAscIdAsc();

    List<SurveyQuestion> findByActiveTrueOrderBySortOrderAscIdAsc();

    boolean existsByCode(String code);

    @Query("select coalesce(max(q.sortOrder), 0) from SurveyQuestion q")
    int maxSortOrder();
}
