package app.quaydesk.auth;

import java.time.Instant;

import app.quaydesk.user.Role;
import jakarta.validation.constraints.NotBlank;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record LoginRequest(@NotBlank String email, @NotBlank String password) {
    }

    public record LoginResponse(String token, Instant expiresAt, Profile user) {
    }

    public record Profile(Long id, String email, String fullName, Role role) {
    }
}
