package app.quaydesk.user;

import java.time.Instant;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class UserDtos {

    private UserDtos() {
    }

    /**
     * Full row for the Team page (admins only). {@code protectedAccount} marks the shared demo sign-ins
     * of a public demo, which cannot be deactivated or have their role changed.
     */
    public record UserView(Long id, String email, String fullName, Role role, boolean active,
            Instant createdAt, long openTickets, boolean protectedAccount) {
    }

    /** Minimal entry for pickers and filters, visible to everyone signed in. */
    public record DirectoryEntry(Long id, String fullName, Role role, boolean active) {
    }

    public record CreateUserRequest(
            @NotBlank @Email @Size(max = 160) String email,
            @NotBlank @Size(max = 120) String fullName,
            @NotNull Role role,
            @NotBlank @Size(min = 8, max = 72, message = "must be 8 to 72 characters") String password) {
    }

    public record UpdateUserRequest(Role role, Boolean active) {
    }

    public record UpdateUserResult(UserView user, int releasedTickets) {
    }
}
