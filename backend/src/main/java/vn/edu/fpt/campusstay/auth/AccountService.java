package vn.edu.fpt.campusstay.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import vn.edu.fpt.campusstay.audit.AuditService;
import vn.edu.fpt.campusstay.audit.AuditTarget;
import vn.edu.fpt.campusstay.common.BusinessException;
import vn.edu.fpt.campusstay.maintenance.TicketQueue;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Staff accounts, managed by SUPER_ADMIN (spec lát 22, 3.1). Never deleted, only locked; there is always one enabled
 * admin left. Every change that alters what a token may do bumps the token version, so old tokens die at once.
 */
@Service
public class AccountService {

    static final Set<Role> STAFF_ROLES = EnumSet.of(Role.DORM_STAFF, Role.DORM_MANAGER, Role.ACCOUNTANT, Role.SUPER_ADMIN);

    public record AccountView(long id, String email, String fullName, Set<Role> roles, boolean enabled,
                              boolean passwordChangeRequired, Instant lastLoginAt) {
        static AccountView of(UserAccount u) {
            return new AccountView(u.getId(), u.getEmail(), u.getFullName(), u.getRoles(), u.isEnabled(),
                    u.isPasswordChangeRequired(), u.getLastLoginAt());
        }
    }

    private final JdbcClient jdbc;
    private final UserAccountRepository users;
    private final PasswordEncoder encoder;
    private final AuditService audit;
    private final AccountMailer mailer;
    private final Duration tempPasswordTtl;
    private final TicketQueue queue;

    public AccountService(JdbcClient jdbc, UserAccountRepository users, PasswordEncoder encoder, AuditService audit,
                          AccountMailer mailer, @Value("${app.accounts.temp-password-ttl}") Duration tempPasswordTtl, TicketQueue queue) {
        this.queue = queue;
        this.jdbc = jdbc;
        this.users = users;
        this.encoder = encoder;
        this.audit = audit;
        this.mailer = mailer;
        this.tempPasswordTtl = tempPasswordTtl;
    }

    @Transactional(readOnly = true)
    public List<AccountView> list() {
        return users.findByStudentIdIsNullOrderByEmail().stream().filter(AccountService::isStaff).map(AccountView::of).toList();
    }

    @Transactional
    public AccountView create(String email, String fullName, Set<Role> roles) {
        checkRoles(roles);
        String normalized = UserAccount.normalizeEmail(email);
        if (users.findByEmail(normalized).isPresent()) {
            throw new BusinessException(HttpStatus.CONFLICT, "EMAIL_TAKEN", "Email này đã có tài khoản");
        }
        UserAccount account = new UserAccount(normalized, null, roles);
        account.setFullName(fullName.trim());
        String temp = issueTemporaryPassword(account);
        users.saveAndFlush(account);
        audit.record("ACCOUNT_CREATE", AuditTarget.account(account.getId()), null, snapshot(account), null);
        mailAfterCommit(account, temp);
        return AccountView.of(account);
    }

    /** {@code null} leaves a field as it is. Changing the roles ends every session of the account. */
    @Transactional
    public AccountView update(long id, String fullName, Set<Role> roles) {
        List<Long> admins = lockEnabledAdmins();
        UserAccount account = staff(id);
        Map<String, Object> before = snapshot(account);
        if (fullName != null) {
            account.setFullName(fullName.trim());
        }
        if (roles != null && !roles.equals(account.getRoles())) {
            checkRoles(roles);
            if (!roles.contains(Role.SUPER_ADMIN)) {
                keepAnotherAdmin(admins, account);
            }
            account.setRoles(roles);
            account.bumpTokenVersion();
        }
        users.saveAndFlush(account);
        if (roles != null && !roles.contains(Role.DORM_STAFF) && !roles.contains(Role.DORM_MANAGER)) {
            queue.release(id, null); // no longer works tickets (nhan-vien-theo-khu 5.4.1)
        }
        audit.record("ACCOUNT_UPDATE", AuditTarget.account(id), before, snapshot(account), null);
        return AccountView.of(account);
    }

    @Transactional
    public AccountView lock(long id) {
        if (Objects.equals(CurrentUser.id(), id)) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "SELF_LOCK", "Bạn không thể tự khóa tài khoản của mình");
        }
        List<Long> admins = lockEnabledAdmins();
        UserAccount account = staff(id);
        Map<String, Object> before = snapshot(account);
        keepAnotherAdmin(admins, account);
        account.setEnabled(false);
        account.bumpTokenVersion();
        users.saveAndFlush(account);
        queue.release(id, null); // the row is locked: no assignment can slip in after this (5.4.1)
        audit.record("ACCOUNT_LOCK", AuditTarget.account(id), before, snapshot(account), null);
        return AccountView.of(account);
    }

    @Transactional
    public AccountView unlock(long id) {
        UserAccount account = staff(id);
        Map<String, Object> before = snapshot(account);
        account.setEnabled(true);
        // A token from before the lock must not come back to life.
        account.bumpTokenVersion();
        users.saveAndFlush(account);
        audit.record("ACCOUNT_UNLOCK", AuditTarget.account(id), before, snapshot(account), null);
        return AccountView.of(account);
    }

    /** A new temporary password goes to the account's own email; the admin never sees it. */
    @Transactional
    public AccountView resetPassword(long id) {
        UserAccount account = staff(id);
        Map<String, Object> before = snapshot(account);
        String temp = issueTemporaryPassword(account);
        users.saveAndFlush(account);
        audit.record("ACCOUNT_RESET_PASSWORD", AuditTarget.account(id), before, snapshot(account), null);
        mailAfterCommit(account, temp);
        return AccountView.of(account);
    }

    private String issueTemporaryPassword(UserAccount account) {
        String temp = Passwords.temporary();
        // Real time, like tokens: demo time travel must not expire it.
        account.setTemporaryPassword(encoder.encode(temp), Instant.now().plus(tempPasswordTtl));
        return temp;
    }

    // After commit only: a rolled-back reset must not mail a password that does not work.
    private void mailAfterCommit(UserAccount account, String temp) {
        String email = account.getEmail();
        String fullName = account.getFullName();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                mailer.sendTemporaryPassword(email, fullName, temp, tempPasswordTtl);
            }
        });
    }

    /**
     * Locks the rows of every enabled admin (in id order, so two callers never deadlock), so that two admins locking
     * or demoting each other at once queue up and the second sees the first one's change (spec 3.1).
     */
    private List<Long> lockEnabledAdmins() {
        return jdbc.sql("""
                        SELECT id FROM users WHERE student_id IS NULL AND enabled AND 'SUPER_ADMIN' = ANY(roles)
                        ORDER BY id FOR UPDATE""")
                .query(Long.class).list();
    }

    private static void keepAnotherAdmin(List<Long> enabledAdmins, UserAccount account) {
        if (enabledAdmins.contains(account.getId()) && enabledAdmins.size() <= 1) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "LAST_ADMIN",
                    "Phải còn ít nhất một quản trị hệ thống đang hoạt động");
        }
    }

    /** A staff account, row-locked; a student's account is not managed here and answers as not found. */
    private UserAccount staff(long id) {
        return users.lockById(id).filter(AccountService::isStaff).orElseThrow(() ->
                new BusinessException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Không tìm thấy tài khoản"));
    }

    private static boolean isStaff(UserAccount u) {
        return u.getStudentId() == null && !u.getRoles().contains(Role.STUDENT);
    }

    private static void checkRoles(Set<Role> roles) {
        if (roles == null || roles.isEmpty() || !STAFF_ROLES.containsAll(roles)) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_ROLES",
                    "Chọn ít nhất một vai trò nhân viên");
        }
    }

    // What the audit log keeps: never the password or its hash.
    private static Map<String, Object> snapshot(UserAccount u) {
        return Map.of("email", u.getEmail(), "fullName", Objects.toString(u.getFullName(), ""),
                "roles", u.getRoles().stream().map(Role::name).sorted().toList(), "enabled", u.isEnabled(),
                "passwordChangeRequired", u.isPasswordChangeRequired(), "tokenVersion", u.getTokenVersion());
    }
}
