package vn.edu.fpt.campusstay.auth;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import vn.edu.fpt.campusstay.common.BusinessException;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Locale;

/** Temporary passwords and the rules for a new one (spec lát 22, 3.2). */
final class Passwords {

    static final int MIN_LENGTH = 10;
    private static final int TEMP_LENGTH = 12;
    // No 0 O 1 l I: the temporary password is read from an email and typed by hand.
    private static final String ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private Passwords() {}

    static String temporary() {
        StringBuilder s = new StringBuilder(TEMP_LENGTH);
        for (int i = 0; i < TEMP_LENGTH; i++) {
            s.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return s.toString();
    }

    /** {@code currentHash}: the password being replaced (the temporary one on first login); the new one must differ. */
    static void checkNew(String newPassword, String email, String currentHash, PasswordEncoder enc) {
        if (newPassword == null || newPassword.length() < MIN_LENGTH) {
            throw weak("Mật khẩu mới cần ít nhất " + MIN_LENGTH + " ký tự");
        }
        // BCrypt reads at most 72 bytes and refuses longer input.
        if (newPassword.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw weak("Mật khẩu mới quá dài (tối đa 72 byte)");
        }
        if (newPassword.trim().toLowerCase(Locale.ROOT).equals(email)) {
            throw weak("Mật khẩu mới không được trùng email");
        }
        if (currentHash != null && enc.matches(newPassword, currentHash)) {
            throw weak("Mật khẩu mới phải khác mật khẩu hiện tại");
        }
    }

    private static BusinessException weak(String message) {
        return new BusinessException(HttpStatus.UNPROCESSABLE_CONTENT, "WEAK_PASSWORD", message);
    }
}
