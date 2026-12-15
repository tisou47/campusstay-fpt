package vn.edu.fpt.campusstay.auth;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UserAccountRepository extends JpaRepository<UserAccount, Long> {

    /** {@code email} must already be normalized with {@link UserAccount#normalizeEmail}. */
    Optional<UserAccount> findByEmail(String email);

    /** {@code emails} must already be normalized with {@link UserAccount#normalizeEmail}. */
    List<UserAccount> findByEmailIn(Collection<String> emails);

    boolean existsByIdAndEnabledTrueAndTokenVersion(Long id, int tokenVersion);

    /** Row lock: two changes to one account (each bumping the token version) run one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM UserAccount u WHERE u.id = :id")
    Optional<UserAccount> lockById(Long id);

    Optional<UserAccount> findByStudentId(Long studentId);

    List<UserAccount> findByStudentIdIn(Collection<Long> studentIds);

    List<UserAccount> findByStudentIdIsNullOrderByEmail();

    /** Any staff account (one not tied to a student) that someone can log in to with a password. */
    boolean existsByStudentIdIsNullAndPasswordHashIsNotNull();
}
