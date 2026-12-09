package vn.edu.fpt.campusstay.student;

import java.util.Optional;

/** Plug for the university's academic system (design 10.1). Today: ImportedStudentAdapter; later a FAP adapter. */
public interface AcademicSystemPort {

    Optional<StudentProfile> findByStudentCode(String code);
}
