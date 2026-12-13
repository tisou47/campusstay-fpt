package vn.edu.fpt.campusstay.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.EnumSet;

/** Creates the first staff account (all staff roles, for the demo) when the users table is empty. */
@Component
public class BootstrapAdmin implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(BootstrapAdmin.class);

    private final UserAccountRepository users;
    private final PasswordEncoder encoder;
    private final String email;
    private final String password;

    public BootstrapAdmin(UserAccountRepository users, PasswordEncoder encoder,
                          @Value("${app.bootstrap-admin.email:}") String email,
                          @Value("${app.bootstrap-admin.password:}") String password) {
        this.users = users;
        this.encoder = encoder;
        this.email = email;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        // Student logins and passwordless staff (demo seed, lát 22) do not count: someone must still be able to log in and manage.
        if (!StringUtils.hasText(email) || !StringUtils.hasText(password)
                || users.existsByStudentIdIsNullAndPasswordHashIsNotNull()
                || users.findByEmail(UserAccount.normalizeEmail(email)).isPresent()) {
            return;
        }
        users.save(new UserAccount(email, encoder.encode(password),
                EnumSet.of(Role.SUPER_ADMIN, Role.DORM_MANAGER, Role.ACCOUNTANT, Role.DORM_STAFF)));
        log.info("Created bootstrap admin {}", UserAccount.normalizeEmail(email));
    }
}
