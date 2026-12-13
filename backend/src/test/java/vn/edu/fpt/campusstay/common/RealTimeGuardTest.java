package vn.edu.fpt.campusstay.common;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Spec slice 5 §7.12: business code reads time only from the injected Clock (demo time travel moves it). Fails on
 * any {@code X.now()} without a clock argument, or a real-time {@code Clock.system…()}, in src/main outside the list.
 */
class RealTimeGuardTest {

    private static final Pattern REAL_TIME = Pattern.compile(
            "\\b(Instant|LocalDate|LocalDateTime|LocalTime|OffsetDateTime|ZonedDateTime|Year|YearMonth)\\.now\\(\\s*\\)"
                    + "|\\bClock\\.system(UTC|DefaultZone)?\\(");

    /** File name → why it must keep real time. Everything else uses the business Clock. */
    private static final Map<String, String> ALLOWED = Map.of(
            "JwtService.java", "token expiry stays real so time travel never logs anyone out",
            "OtpService.java", "OTP expiry and request limits stay real so a code just mailed still works",
            "AuthService.java", "temporary-password expiry and last login stay real, like the token",
            "AccountService.java", "temporary-password expiry is real time, like the token",
            "GroupCodeGuard.java", "group-code guessing limit: a rate limit, real time like OTP",
            "ClockConfig.java", "the real-time base that BusinessClock adds its offset to");

    @Test
    void noRealTimeReadsOutsideAllowList() throws IOException {
        List<String> violations = new ArrayList<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                if (ALLOWED.containsKey(file.getFileName().toString())) {
                    continue;
                }
                List<String> lines = Files.readAllLines(file);
                for (int i = 0; i < lines.size(); i++) {
                    if (REAL_TIME.matcher(lines.get(i)).find()) {
                        violations.add(file + ":" + (i + 1) + "  " + lines.get(i).trim());
                    }
                }
            }
        }
        assertThat(violations).as("real-time reads in business code").isEmpty();
    }

    @Test
    void patternCatchesTheForms() {
        assertThat(REAL_TIME.matcher("Instant now = Instant.now();").find()).isTrue();
        assertThat(REAL_TIME.matcher("LocalDate.now( )").find()).isTrue();
        assertThat(REAL_TIME.matcher("Clock.systemUTC()").find()).isTrue();
        assertThat(REAL_TIME.matcher("LocalDate.now(clock)").find()).isFalse();
        assertThat(REAL_TIME.matcher("clock.instant()").find()).isFalse();
    }
}
