package vn.edu.fpt.campusstay.student;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/** Reads the students table, filled from imported files. */
@Component
class ImportedStudentAdapter implements AcademicSystemPort {

    private final StudentRepository students;

    ImportedStudentAdapter(StudentRepository students) {
        this.students = students;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<StudentProfile> findByStudentCode(String code) {
        return students.findByStudentCode(StudentCodes.normalize(code)).map(s -> new StudentProfile(
                s.getStudentCode(), s.getFullName(), s.getEmail(), s.getGender(), s.getCohort(), s.getMajor(),
                s.getAcademicStatus()));
    }
}
