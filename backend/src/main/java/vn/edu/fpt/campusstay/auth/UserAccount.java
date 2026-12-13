package vn.edu.fpt.campusstay.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Entity
@Table(name = "users")
public class UserAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String email;

    private String passwordHash;

    private Long studentId;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(columnDefinition = "text[]")
    private String[] roles;

    private boolean enabled = true;

    private String fullName;

    /** Goes up whenever every token issued so far must stop working (lock, role change, password change, logout-all). */
    private int tokenVersion;

    private boolean passwordChangeRequired;

    private Instant tempPasswordExpiresAt;

    private Instant lastLoginAt;

    protected UserAccount() {}

    public UserAccount(String email, String passwordHash, Set<Role> roles) {
        this.email = normalizeEmail(email);
        this.passwordHash = passwordHash;
        this.roles = roles.stream().map(Role::name).sorted().toArray(String[]::new);
    }

    /** A student login: no password (OTP only), linked to the profile. */
    public static UserAccount student(String email, long studentId) {
        UserAccount account = new UserAccount(email, null, Set.of(Role.STUDENT));
        account.studentId = studentId;
        return account;
    }

    public static String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    public Long getId() { return id; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public boolean isEnabled() { return enabled; }

    public Set<Role> getRoles() {
        return Arrays.stream(roles).map(Role::valueOf).collect(Collectors.toCollection(() -> EnumSet.noneOf(Role.class)));
    }

    public void disable() { this.enabled = false; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public void setEmail(String email) { this.email = normalizeEmail(email); }
    public Long getStudentId() { return studentId; }

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public int getTokenVersion() { return tokenVersion; }
    public void bumpTokenVersion() { this.tokenVersion++; }
    public boolean isPasswordChangeRequired() { return passwordChangeRequired; }
    public Instant getTempPasswordExpiresAt() { return tempPasswordExpiresAt; }
    public Instant getLastLoginAt() { return lastLoginAt; }
    public void setLastLoginAt(Instant lastLoginAt) { this.lastLoginAt = lastLoginAt; }

    /** Issued by an admin: works until {@code expiresAt}, and only to choose a new password. Ends every session. */
    public void setTemporaryPassword(String hash, Instant expiresAt) {
        this.passwordHash = hash;
        this.passwordChangeRequired = true;
        this.tempPasswordExpiresAt = expiresAt;
        this.tokenVersion++;
    }

    /** Chosen by the user. Ends every session; the caller issues a fresh token. */
    public void changePassword(String hash) {
        this.passwordHash = hash;
        this.passwordChangeRequired = false;
        this.tempPasswordExpiresAt = null;
        this.tokenVersion++;
    }

    public void setRoles(Set<Role> roles) {
        this.roles = roles.stream().map(Role::name).sorted().toArray(String[]::new);
    }
}
