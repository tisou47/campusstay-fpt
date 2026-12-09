package vn.edu.fpt.campusstay.common;

import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import vn.edu.fpt.campusstay.auth.CurrentUser;

import java.time.Instant;

/** created_at / updated_at (real time, an audit trail, not business time) and updated_by. */
@MappedSuperclass
public abstract class AuditedEntity {

    @CreationTimestamp
    private Instant createdAt;

    @UpdateTimestamp
    private Instant updatedAt;

    private Long updatedBy;

    @PrePersist
    @PreUpdate
    void stampUser() {
        updatedBy = CurrentUser.id();
    }

    public Instant getUpdatedAt() { return updatedAt; }
}
