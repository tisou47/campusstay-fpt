package vn.edu.fpt.campusstay.student;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.fpt.campusstay.common.LikePattern;
import vn.edu.fpt.campusstay.auth.UserAccount;
import vn.edu.fpt.campusstay.auth.UserAccountRepository;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.common.Gender;
import vn.edu.fpt.campusstay.common.PageResult;
import vn.edu.fpt.campusstay.settings.SettingKey;
import vn.edu.fpt.campusstay.settings.SettingsService;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class StudentService {

    /** {@code lifestyle} is only filled where the caller may see survey answers (manager, the student). */
    public record StudentView(long id, String studentCode, String email, String fullName, Gender gender, String cohort,
                              String major, AcademicStatus academicStatus, boolean surveyDone,
                              Map<String, Integer> lifestyle, Instant lifestyleUpdatedAt, Instant importedAt,
                              boolean erased) {
        static StudentView of(Student s, Map<String, Integer> lifestyle) {
            return new StudentView(s.getId(), s.getStudentCode(), s.getEmail(), s.getFullName(), s.getGender(),
                    s.getCohort(), s.getMajor(), s.getAcademicStatus(), s.getLifestyleUpdatedAt() != null, lifestyle,
                    s.getLifestyleUpdatedAt(), s.getImportedAt(), s.getErasedAt() != null);
        }
    }

    private static final TypeReference<Map<String, Integer>> ANSWERS = new TypeReference<>() {};
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final StudentRepository students;
    private final UserAccountRepository users;
    private final SettingsService settings;
    private final StudentUsage usage;
    private final JdbcClient jdbc;
    private final JsonMapper json;

    public StudentService(StudentRepository students, UserAccountRepository users, SettingsService settings,
                          StudentUsage usage, JdbcClient jdbc, JsonMapper json) {
        this.students = students;
        this.users = users;
        this.settings = settings;
        this.usage = usage;
        this.jdbc = jdbc;
        this.json = json;
    }

    @Transactional(readOnly = true)
    public PageResult<StudentView> search(String q, String cohort, String major, Gender gender, AcademicStatus status,
                                          int page, int size) {
        String like = StringUtils.hasText(q) ? LikePattern.contains(q) : null;
        Page<Student> found = students.search(like, blankToNull(cohort), blankToNull(major), gender, status,
                PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 500)));
        return PageResult.of(found.map(s -> StudentView.of(s, null)));
    }

    @Transactional(readOnly = true)
    public StudentView get(long id, boolean withLifestyle) {
        Student s = find(id);
        return StudentView.of(s, withLifestyle ? answers(id) : null);
    }

    @Transactional
    public StudentView create(StudentController.StudentRequest r) {
        String code = StudentCodes.normalize(r.studentCode());
        if (!StringUtils.hasText(code) || !codePattern().matcher(code).matches()) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_STUDENT_CODE",
                    "MSSV " + (code == null ? "" : code) + " không đúng định dạng (xem màn Cấu hình)");
        }
        if (students.existsByStudentCode(code)) {
            throw new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_STUDENT_CODE", "MSSV " + code + " đã tồn tại");
        }
        Student.Fields f = fields(code, r, AcademicStatus.ACTIVE);
        checkEmail(f.email(), null);
        Student s = save(new Student(code, f));
        return StudentView.of(s, null);
    }

    @Transactional
    public StudentView update(long id, StudentController.StudentRequest r) {
        lock("id = ?", id);
        Student s = find(id);
        if (s.getErasedAt() != null) {
            throw new BusinessException(HttpStatus.CONFLICT, "STUDENT_ERASED",
                    "Sinh viên này đã xóa dữ liệu theo yêu cầu nên không sửa được hồ sơ");
        }
        Student.Fields f = fields(s.getStudentCode(), r, s.getAcademicStatus());
        checkEmail(f.email(), id);
        s.apply(f);
        return StudentView.of(save(s), null);
    }

    @Transactional
    public void delete(long id) {
        Student s = find(id);
        if (usage.isReferenced(id)) {
            throw new BusinessException(HttpStatus.CONFLICT, "IN_USE",
                    "Sinh viên đã có dữ liệu nghiệp vụ nên không xóa được; hãy đổi trạng thái học tập");
        }
        users.findByStudentId(id).ifPresent(users::delete); // OTP codes go with it (ON DELETE CASCADE)
        users.flush();
        students.delete(s);
    }

    /** Before loading profiles to change: a save writes every column, so a stale copy would undo an erasure. */
    void lock(String where, Object param) {
        jdbc.sql("SELECT id FROM students WHERE " + where + " ORDER BY id FOR NO KEY UPDATE").param(param).query(Long.class).list();
    }

    Student save(Student s) {
        saveAll(List.of(s));
        return s;
    }

    /**
     * Saves the profiles and keeps their logins in step: same email, locked while DROPPED. One account query and one
     * flush at the end: a flush checks every loaded entity,
     * so one per row made the import slower with the square of its size.
     */
    void saveAll(List<Student> list) {
        students.saveAll(list);
        Map<Long, UserAccount> accounts = users.findByStudentIdIn(list.stream().map(Student::getId).toList()).stream()
                .collect(Collectors.toMap(UserAccount::getStudentId, a -> a));
        for (Student s : list) {
            UserAccount account = accounts.get(s.getId());
            if (account == null) {
                account = UserAccount.student(s.getEmail(), s.getId());
            }
            account.setEmail(s.getEmail());
            account.setEnabled(s.getAcademicStatus() != AcademicStatus.DROPPED);
            users.save(account);
        }
        users.flush();
    }

    Pattern codePattern() {
        return Pattern.compile(settings.getString(SettingKey.STUDENT_CODE_PATTERN));
    }

    /** True when another account (staff, or a different student) already uses this normalized email. */
    boolean emailTaken(String email, Long studentId) {
        return users.findByEmail(email).filter(u -> studentId == null || !studentId.equals(u.getStudentId())).isPresent();
    }

    Map<String, Integer> answers(long studentId) {
        String raw = jdbc.sql("SELECT lifestyle::text FROM students WHERE id = ?").param(studentId)
                .query(String.class).optional().orElse(null);
        return raw == null ? null : json.readValue(raw, ANSWERS);
    }

    Student find(long id) {
        return students.findById(id).orElseThrow(BusinessException::notFound);
    }

    static boolean validEmail(String normalized) {
        return EMAIL.matcher(normalized).matches();
    }

    private void checkEmail(String email, Long studentId) {
        if (!validEmail(email)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Dữ liệu không hợp lệ",
                    Map.of("email", "Email không hợp lệ"));
        }
        if (emailTaken(email, studentId)) {
            throw new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_EMAIL", "Email " + email + " đã thuộc về tài khoản khác");
        }
    }

    private static Student.Fields fields(String code, StudentController.StudentRequest r, AcademicStatus defaultStatus) {
        Optional<StudentCodes.Derived> derived = StudentCodes.derive(code);
        String cohort = upperOrNull(r.cohort());
        String major = upperOrNull(r.major());
        if (cohort == null || major == null) {
            if (derived.isEmpty()) {
                throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "COHORT_MAJOR_REQUIRED",
                        "MSSV " + code + " không theo quy ước nên phải nhập khóa và ngành");
            }
            cohort = cohort == null ? derived.get().cohort() : cohort;
            major = major == null ? derived.get().major() : major;
        }
        return new Student.Fields(r.fullName().trim(), UserAccount.normalizeEmail(r.email()), r.gender(), cohort, major,
                r.academicStatus() == null ? defaultStatus : r.academicStatus());
    }

    static String upperOrNull(String s) {
        return StringUtils.hasText(s) ? s.trim().toUpperCase(Locale.ROOT) : null;
    }

    private static String blankToNull(String s) {
        return StringUtils.hasText(s) ? s.trim() : null;
    }
}
