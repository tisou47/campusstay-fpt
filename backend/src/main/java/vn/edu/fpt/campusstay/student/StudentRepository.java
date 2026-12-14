package vn.edu.fpt.campusstay.student;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import vn.edu.fpt.campusstay.common.Gender;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface StudentRepository extends JpaRepository<Student, Long> {

    Optional<Student> findByStudentCode(String studentCode);

    boolean existsByStudentCode(String studentCode);

    List<Student> findByStudentCodeIn(Collection<String> codes);

    /** {@code q} must be lower-case with % wildcards already added, or null. */
    @Query("""
            select s from Student s
            where (:q is null or lower(s.studentCode) like :q escape '\\' or lower(s.fullName) like :q escape '\\' or s.email like :q escape '\\')
              and (:cohort is null or s.cohort = :cohort)
              and (:major is null or s.major = :major)
              and (:gender is null or s.gender = :gender)
              and (:status is null or s.academicStatus = :status)
            order by s.studentCode""")
    Page<Student> search(String q, String cohort, String major, Gender gender, AcademicStatus status, Pageable page);
}
