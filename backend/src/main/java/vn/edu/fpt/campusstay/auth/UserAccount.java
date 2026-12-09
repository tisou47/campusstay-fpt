package vn.edu.fpt.campusstay.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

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
}
