package vn.edu.fpt.campusstay.student;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import vn.edu.fpt.campusstay.common.AuditedEntity;

/** A 1–5 scale question. Answers are stored by code, so the code never changes after creation. */
@Entity
@Table(name = "survey_questions")
public class SurveyQuestion extends AuditedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String code;
    private String text;
    private String lowLabel;
    private String highLabel;
    private int weight;
    private int sortOrder;
    private boolean active = true;

    protected SurveyQuestion() {}

    SurveyQuestion(String code) {
        this.code = code;
    }

    void apply(SurveyQuestionController.QuestionRequest r, int sortOrder) {
        text = r.text().trim();
        lowLabel = r.lowLabel().trim();
        highLabel = r.highLabel().trim();
        weight = r.weight();
        this.sortOrder = sortOrder;
        active = r.active() == null || r.active();
    }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public String getText() { return text; }
    public String getLowLabel() { return lowLabel; }
    public String getHighLabel() { return highLabel; }
    public int getWeight() { return weight; }
    public int getSortOrder() { return sortOrder; }
    public boolean isActive() { return active; }
}
