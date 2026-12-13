package vn.edu.fpt.campusstay.auth;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.List;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(SecurityConfig.class);

    private final SecretKey key;

    public SecurityConfig(@Value("${app.jwt.secret:}") String secret) {
        byte[] bytes;
        if (secret == null || secret.isBlank()) {
            // No committed default: an unset secret gets a random key, so tokens only die on restart.
            bytes = new byte[32];
            new SecureRandom().nextBytes(bytes);
            log.warn("JWT_SECRET is not set; using a random key (all logins end when the server restarts)");
        } else {
            bytes = secret.getBytes(StandardCharsets.UTF_8);
            if (bytes.length < 32) {
                throw new IllegalStateException("app.jwt.secret must be at least 32 bytes");
            }
        }
        this.key = new SecretKeySpec(bytes, "HmacSHA256");
    }

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, UserAccountRepository users) throws Exception {
        http.csrf(c -> c.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/api/v1/auth/login", "/api/v1/auth/otp/request", "/api/v1/auth/otp/verify", "/api/v1/payments/webhook/**", "/actuator/health", "/swagger-ui/**",
                                "/swagger-ui.html", "/v3/api-docs/**", "/error").permitAll()
                        // A temporary-password token opens these three and nothing else (spec lát 22, 3.2).
                        .requestMatchers("/api/v1/auth/me", "/api/v1/auth/change-password", "/api/v1/auth/logout-all").authenticated()
                        .requestMatchers(r -> passwordChangePending()).denyAll()
                        // Reading the admin API is for any staff member; writes are narrowed per method.
                        .requestMatchers("/api/v1/admin/**")
                        .hasAnyRole("DORM_STAFF", "DORM_MANAGER", "ACCOUNTANT", "SUPER_ADMIN")
                        // Student portal: own data only, resolved from the token, never from an id in the URL.
                        .requestMatchers("/api/v1/me/**").hasRole("STUDENT")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(o -> o
                        .jwt(j -> j.jwtAuthenticationConverter(enabledUsersOnly(users, jwtAuthenticationConverter())))
                        .authenticationEntryPoint((req, res, e) ->
                                writeError(res, HttpServletResponse.SC_UNAUTHORIZED, "UNAUTHORIZED", "Bạn cần đăng nhập"))
                        .accessDeniedHandler((req, res, e) -> forbidden(res)))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((req, res, ex) ->
                                writeError(res, HttpServletResponse.SC_UNAUTHORIZED, "UNAUTHORIZED", "Bạn cần đăng nhập"))
                        .accessDeniedHandler((req, res, ex) -> forbidden(res)));
        return http.build();
    }

    /** Authorities of a temporary-password token: this one only, no role. */
    static final String PASSWORD_CHANGE = "PASSWORD_CHANGE";

    private static boolean passwordChangePending() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> PASSWORD_CHANGE.equals(a.getAuthority()));
    }

    private static void forbidden(HttpServletResponse res) throws IOException {
        if (passwordChangePending()) {
            writeError(res, HttpServletResponse.SC_FORBIDDEN, "PASSWORD_CHANGE_REQUIRED", "Bạn cần đổi mật khẩu trước khi tiếp tục");
        } else {
            writeError(res, HttpServletResponse.SC_FORBIDDEN, "FORBIDDEN", "Bạn không có quyền thực hiện thao tác này");
        }
    }

    // Fixed codes/messages only, so building the JSON by hand is safe and avoids coupling to a Jackson version.
    private static void writeError(HttpServletResponse res, int status, String code, String message) throws IOException {
        res.setStatus(status);
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.setCharacterEncoding(StandardCharsets.UTF_8.name());
        res.getWriter().write("{\"code\":\"" + code + "\",\"message\":\"" + message + "\",\"details\":null}");
    }

    private JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName("roles");
        authorities.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> Boolean.TRUE.equals(jwt.getClaim(JwtService.PASSWORD_CHANGE_CLAIM))
                ? List.of(new SimpleGrantedAuthority(PASSWORD_CHANGE))
                : authorities.convert(jwt));
        return converter;
    }

    /**
     * A token outlives a lock-out or a role change, so every request re-checks the account and the token version
     * (one primary-key lookup). A token without {@code ver} predates lát 22 and is refused (spec 4.2).
     */
    private static Converter<Jwt, AbstractAuthenticationToken> enabledUsersOnly(
            UserAccountRepository users, JwtAuthenticationConverter delegate) {
        return jwt -> {
            if (!(jwt.getClaim("ver") instanceof Number ver)
                    || !users.existsByIdAndEnabledTrueAndTokenVersion(Long.valueOf(jwt.getSubject()), ver.intValue())) {
                throw new DisabledException("Account disabled or token revoked");
            }
            return delegate.convert(jwt);
        };
    }

    @Bean
    JwtEncoder jwtEncoder() {
        return new NimbusJwtEncoder(new ImmutableSecret<>(key));
    }

    @Bean
    JwtDecoder jwtDecoder() {
        return NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
