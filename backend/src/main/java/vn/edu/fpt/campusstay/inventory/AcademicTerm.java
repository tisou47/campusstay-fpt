package vn.edu.fpt.campusstay.inventory;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import vn.edu.fpt.campusstay.common.AuditedEntity;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "academic_terms")
public class AcademicTerm extends AuditedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Enumerated(EnumType.STRING)
    private Season season;
    private int year;
    private String code;
    private String name;
    private LocalDate startDate;
    private LocalDate endDate;
    private Instant renewalOpenAt;
    private Instant renewalCloseAt;
    private Instant registrationOpenAt;
    private Instant registrationCloseAt;
    @Enumerated(EnumType.STRING)
    private TermStatus status = TermStatus.DRAFT;

    protected AcademicTerm() {}

    AcademicTerm(Season season, int year) {
        this.season = season;
        this.year = year;
        this.code = season.code(year);
    }

    void apply(TermController.TermRequest r) {
        name = r.name() == null || r.name().isBlank() ? season.displayName(year) : r.name().trim();
        startDate = r.startDate();
        endDate = r.endDate();
        renewalOpenAt = r.renewalOpenAt();
        renewalCloseAt = r.renewalCloseAt();
        registrationOpenAt = r.registrationOpenAt();
        registrationCloseAt = r.registrationCloseAt();
    }

    void setStatus(TermStatus status) { this.status = status; }

    boolean isEditable() {
        return status == TermStatus.DRAFT || status == TermStatus.OPEN;
    }

    public Long getId() { return id; }
    public Season getSeason() { return season; }
    public int getYear() { return year; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }
    public Instant getRenewalOpenAt() { return renewalOpenAt; }
    public Instant getRenewalCloseAt() { return renewalCloseAt; }
    public Instant getRegistrationOpenAt() { return registrationOpenAt; }
    public Instant getRegistrationCloseAt() { return registrationCloseAt; }
    public TermStatus getStatus() { return status; }
}
