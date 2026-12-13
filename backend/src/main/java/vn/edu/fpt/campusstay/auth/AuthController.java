package vn.edu.fpt.campusstay.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    public record LoginRequest(@NotBlank String email, @NotBlank String password) {}

    private final AuthService authService;
    private final OtpService otpService;

    public AuthController(AuthService authService, OtpService otpService) {
        this.otpService = otpService;
        this.authService = authService;
    }

    @PostMapping("/login")
    AuthService.LoginResult login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request.email(), request.password());
    }

    @GetMapping("/me")
    AuthService.UserView me(@AuthenticationPrincipal Jwt jwt) {
        return authService.me(Long.parseLong(jwt.getSubject()));
    }

    public record ChangePasswordRequest(@NotBlank String currentPassword, @NotBlank String newPassword) {}

    /** Also works with a temporary-password token; answers with a fresh token, every older one stops working. */
    @PostMapping("/change-password")
    AuthService.LoginResult changePassword(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ChangePasswordRequest request) {
        return authService.changePassword(Long.parseLong(jwt.getSubject()), request.currentPassword(), request.newPassword());
    }

    @PostMapping("/logout-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logoutAll(@AuthenticationPrincipal Jwt jwt) {
        authService.logoutAll(Long.parseLong(jwt.getSubject()));
    }

    public record OtpRequest(@NotBlank @Size(max = 30) String studentCode) {}

    /** {@code app}: true from the mobile app, which gets a longer-lived token; the web leaves it out. */
    public record OtpVerifyRequest(@NotBlank @Size(max = 30) String studentCode, @NotBlank @Size(max = 10) String code,
                                   Boolean app) {}

    /** Always 202 with the same body, whether or not the MSSV exists (no enumeration). */
    @PostMapping("/otp/request")
    @ResponseStatus(HttpStatus.ACCEPTED)
    Map<String, String> requestOtp(@Valid @RequestBody OtpRequest request) {
        otpService.request(request.studentCode());
        return Map.of("message", OtpService.ACCEPTED);
    }

    @PostMapping("/otp/verify")
    AuthService.LoginResult verifyOtp(@Valid @RequestBody OtpVerifyRequest request) {
        return otpService.verify(request.studentCode(), request.code(), Boolean.TRUE.equals(request.app()));
    }
}
