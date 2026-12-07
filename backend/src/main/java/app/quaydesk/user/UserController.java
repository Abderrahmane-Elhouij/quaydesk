package app.quaydesk.user;

import java.util.List;

import app.quaydesk.auth.AuthUser;
import app.quaydesk.user.UserDtos.CreateUserRequest;
import app.quaydesk.user.UserDtos.DirectoryEntry;
import app.quaydesk.user.UserDtos.UpdateUserRequest;
import app.quaydesk.user.UserDtos.UpdateUserResult;
import app.quaydesk.user.UserDtos.UserView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
@Tag(name = "Team")
public class UserController {

    private final UserService users;

    public UserController(UserService users) {
        this.users = users;
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Team members with their open ticket count")
    public List<UserView> list() {
        return users.list();
    }

    @GetMapping("/directory")
    @Operation(summary = "Names and roles for pickers and filters")
    public List<DirectoryEntry> directory() {
        return users.directory();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Add a team member")
    public UserView create(@Valid @RequestBody CreateUserRequest request) {
        return users.create(request);
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Change role or deactivate; deactivating releases the person's open tickets")
    public UpdateUserResult update(@PathVariable long id, @RequestBody UpdateUserRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return users.update(id, request, AuthUser.from(jwt));
    }
}
