package vn.edu.fpt.campusstay.student;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** MSSV convention: 2 letters = major, next 2 digits = cohort (SE180123 → SE, K18). */
final class StudentCodes {

    record Derived(String major, String cohort) {}

    private static final Pattern CONVENTION = Pattern.compile("^([A-Z]{2})(\\d{2})");

    private StudentCodes() {}

    static String normalize(String code) {
        return code == null ? null : code.trim().toUpperCase(Locale.ROOT);
    }

    /** Empty when the code does not follow the convention (e.g. the pattern setting was changed). */
    static Optional<Derived> derive(String code) {
        Matcher m = CONVENTION.matcher(code);
        return m.find() ? Optional.of(new Derived(m.group(1), "K" + m.group(2))) : Optional.empty();
    }
}
