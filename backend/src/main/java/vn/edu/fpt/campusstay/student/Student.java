package vn.edu.fpt.campusstay.student;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import vn.edu.fpt.campusstay.common.AuditedEntity;
import vn.edu.fpt.campusstay.common.Gender;

import java.time.Instant;
import java.util.Objects;

/** Survey answers (lifestyle JSONB) are read and written by SurveyService with SQL, never through this entity. */
@Entity
@Table(name = "students")
public class Student extends AuditedEntity {

    /** The editable fields, already normalized (code upper-case, email lower-case, cohort/major filled). */
    record Fields(String fullName, String email, Gender gender, String cohort, String major, AcademicStatus status) {}

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String studentCode;
    private String email;
    private String fullName;
    @Enumerated(EnumType.STRING)
    private Gender gender;
    private String cohort;
    private String major;
    @Enumerated(EnumType.STRING)
    private AcademicStatus academicStatus;
    @Column(insertable = false, updatable = false)
    private Instant lifestyleUpdatedAt;
    private Instant importedAt;
    /** Set by PrivacyService when the person asked for erasure: nothing may be written back. */
    @Column(insertable = false, updatable = false)
    private Instant erasedAt;

    protected Student() {}

    Student(String studentCode, Fields f) {
        this.studentCode = studentCode;
        apply(f);
    }

    void apply(Fields f) {
        email = f.email();
        fullName = f.fullName();
        gender = f.gender();
        cohort = f.cohort();
        major = f.major();
        academicStatus = f.status();
    }

    boolean sameAs(Fields f) {
        return Objects.equals(fields(), f);
    }

    Fields fields() {
        return new Fields(fullName, email, gender, cohort, major, academicStatus);
    }

    void markImported(Instant at) { importedAt = at; }

    public Long getId() { return id; }
    public String getStudentCode() { return studentCode; }
    public String getEmail() { return email; }
    public String getFullName() { return fullName; }
    public Gender getGender() { return gender; }
    public String getCohort() { return cohort; }
    public String getMajor() { return major; }
    public AcademicStatus getAcademicStatus() { return academicStatus; }
    public Instant getLifestyleUpdatedAt() { return lifestyleUpdatedAt; }
    public Instant getImportedAt() { return importedAt; }
    public Instant getErasedAt() { return erasedAt; }
}
