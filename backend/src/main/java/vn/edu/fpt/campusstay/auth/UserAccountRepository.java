package vn.edu.fpt.campusstay.auth;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserAccountRepository extends JpaRepository<UserAccount, Long> {

    /** {@code email} must already be normalized with {@link UserAccount#normalizeEmail}. */
    Optional<UserAccount> findByEmail(String email);

    boolean existsByIdAndEnabledTrueAndTokenVersion(Long id, int tokenVersion);

    Optional<UserAccount> findByStudentId(Long studentId);

    /** Any staff account (one not tied to a student). */
    boolean existsByStudentIdIsNull();
}
