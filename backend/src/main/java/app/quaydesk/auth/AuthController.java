package app.quaydesk.auth;

import app.quaydesk.auth.AuthDtos.LoginRequest;
import app.quaydesk.auth.AuthDtos.LoginResponse;
import app.quaydesk.auth.AuthDtos.Profile;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Auth")
public class AuthController {

    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/login")
    @Operation(summary = "Exchange email and password for a JWT")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return auth.login(request.email(), request.password());
    }

    @GetMapping("/me")
    @Operation(summary = "Profile of the signed-in user")
    public Profile me(@AuthenticationPrincipal Jwt jwt) {
        return auth.profile(Long.parseLong(jwt.getSubject()));
    }
}
