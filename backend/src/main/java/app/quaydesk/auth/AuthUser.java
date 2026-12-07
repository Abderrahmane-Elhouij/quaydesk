package app.quaydesk.auth;

import java.util.List;

import app.quaydesk.user.Role;
import org.springframework.security.oauth2.jwt.Jwt;

/** The signed-in person, rebuilt from the token on every request (no session, no DB lookup). */
public record AuthUser(long id, String name, Role role) {

    public static AuthUser from(Jwt jwt) {
        List<String> roles = jwt.getClaimAsStringList("roles");
        Role role = roles != null && roles.contains(Role.ADMIN.name()) ? Role.ADMIN : Role.AGENT;
        return new AuthUser(Long.parseLong(jwt.getSubject()), jwt.getClaimAsString("name"), role);
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }
}
