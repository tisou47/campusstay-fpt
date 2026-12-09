package vn.edu.fpt.campusstay.auth;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

/** Id of the logged-in user (the JWT subject), for audit columns such as {@code updated_by}. */
public final class CurrentUser {

    private CurrentUser() {}

    public static Long id() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getPrincipal() instanceof Jwt jwt ? Long.valueOf(jwt.getSubject()) : null;
    }
}
