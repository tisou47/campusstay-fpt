package vn.edu.fpt.campusstay.student;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import vn.edu.fpt.campusstay.auth.CurrentUser;
import vn.edu.fpt.campusstay.auth.UserAccount;
import vn.edu.fpt.campusstay.auth.UserAccountRepository;
import vn.edu.fpt.campusstay.common.BusinessException;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** Lifestyle survey: questions managed by the dorm manager, answers stored per student in students.lifestyle. */
@Service
public class SurveyService {

    public record QuestionView(long id, String code, String text, String lowLabel, String highLabel, int weight,
                               int sortOrder, boolean active) {
        static QuestionView of(SurveyQuestion q) {
            return new QuestionView(q.getId(), q.getCode(), q.getText(), q.getLowLabel(), q.getHighLabel(),
                    q.getWeight(), q.getSortOrder(), q.isActive());
        }
    }

    /** Active questions in order, the stored answers, and the active questions still unanswered ("new questions"). */
    public record SurveyView(List<QuestionView> questions, Map<String, Integer> answers, Instant updatedAt,
                             List<String> missing) {}

    private final SurveyQuestionRepository questions;
    private final StudentService students;
    private final UserAccountRepository users;
    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final Clock clock;

    public SurveyService(SurveyQuestionRepository questions, StudentService students, UserAccountRepository users,
                         JdbcClient jdbc, JsonMapper json, Clock clock) {
        this.questions = questions;
        this.students = students;
        this.users = users;
        this.jdbc = jdbc;
        this.json = json;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<QuestionView> questions() {
        return questions.findAllByOrderBySortOrderAscIdAsc().stream().map(QuestionView::of).toList();
    }

    @Transactional
    public QuestionView create(SurveyQuestionController.QuestionRequest r) {
        if (questions.existsByCode(r.code())) {
            throw new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_CODE", "Mã " + r.code() + " đã được dùng");
        }
        SurveyQuestion q = new SurveyQuestion(r.code());
        q.apply(r, r.sortOrder() != null ? r.sortOrder() : questions.maxSortOrder() + 10);
        return QuestionView.of(questions.save(q));
    }

    /** Text, labels, weight, order and active can change; the code cannot, and stored answers stay as they are. */
    @Transactional
    public QuestionView update(long id, SurveyQuestionController.QuestionRequest r) {
        SurveyQuestion q = find(id);
        q.apply(r, r.sortOrder() != null ? r.sortOrder() : q.getSortOrder());
        return QuestionView.of(questions.saveAndFlush(q));
    }

    @Transactional
    public void delete(long id) {
        SurveyQuestion q = find(id);
        boolean answered = jdbc.sql("SELECT EXISTS (SELECT 1 FROM students WHERE lifestyle -> ?::text IS NOT NULL)")
                .param(q.getCode()).query(Boolean.class).single();
        if (answered) {
            throw new BusinessException(HttpStatus.CONFLICT, "IN_USE",
                    "Câu hỏi đã có sinh viên trả lời nên không xóa được; hãy vô hiệu hóa để ẩn khỏi khảo sát");
        }
        questions.delete(q);
    }

    /** The logged-in student's profile id (the /me endpoints are STUDENT-only by URL rule). */
    @Transactional(readOnly = true)
    public long currentStudentId() {
        return users.findById(CurrentUser.id()).map(UserAccount::getStudentId)
                .orElseThrow(BusinessException::notFound);
    }

    @Transactional(readOnly = true)
    public SurveyView survey(long studentId) {
        Student s = students.find(studentId);
        List<SurveyQuestion> active = questions.findByActiveTrueOrderBySortOrderAscIdAsc();
        Map<String, Integer> answers = students.answers(studentId);
        Map<String, Integer> known = answers == null ? Map.of() : answers;
        return new SurveyView(active.stream().map(QuestionView::of).toList(), answers, s.getLifestyleUpdatedAt(),
                active.stream().map(SurveyQuestion::getCode).filter(c -> !known.containsKey(c)).toList());
    }

    /**
     * Every active question must be answered with a whole number 1–5; codes of other (unknown or inactive) questions
     * are refused. Answers kept for inactive questions are preserved, so reactivating one loses nothing.
     */
    @Transactional
    public SurveyView submit(long studentId, Map<String, Object> submitted) {
        Set<String> active = questions.findByActiveTrueOrderBySortOrderAscIdAsc().stream()
                .map(SurveyQuestion::getCode).collect(Collectors.toSet());
        List<String> unknown = new ArrayList<>();
        List<String> invalid = new ArrayList<>();
        submitted.forEach((code, value) -> {
            if (!active.contains(code)) {
                unknown.add(code);
            } else if (!(value instanceof Integer i) || i < 1 || i > 5) {
                invalid.add(code);
            }
        });
        List<String> missing = active.stream().filter(c -> !submitted.containsKey(c)).sorted().toList();
        if (!unknown.isEmpty() || !invalid.isEmpty() || !missing.isEmpty()) {
            Map<String, Object> details = new LinkedHashMap<>();
            if (!missing.isEmpty()) details.put("missing", missing);
            if (!unknown.isEmpty()) details.put("unknown", unknown);
            if (!invalid.isEmpty()) details.put("invalid", invalid);
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_SURVEY",
                    "Câu trả lời khảo sát chưa hợp lệ: cần trả lời đủ mọi câu, mỗi câu từ 1 đến 5", details);
        }
        Map<String, Integer> merged = new TreeMap<>();
        Map<String, Integer> old = students.answers(studentId);
        if (old != null) {
            merged.putAll(old);
        }
        submitted.forEach((code, value) -> merged.put(code, (Integer) value));
        jdbc.sql("UPDATE students SET lifestyle = ?::jsonb, lifestyle_updated_at = ? WHERE id = ? AND erased_at IS NULL")
                .params(json.writeValueAsString(merged), Timestamp.from(clock.instant()), studentId).update();
        return survey(studentId);
    }

    private SurveyQuestion find(long id) {
        return questions.findById(id).orElseThrow(BusinessException::notFound);
    }
}
