package app.quaydesk.auth;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import app.quaydesk.auth.AuthDtos.LoginResponse;
import app.quaydesk.auth.AuthDtos.Profile;
import app.quaydesk.config.AppProperties;
import app.quaydesk.user.AppUser;
import app.quaydesk.user.UserRepository;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;
    private final AppProperties props;
    private final Clock clock;
    /** Compared against when the email is unknown, so both failure paths take about as long. */
    private final String timingDummyHash;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder, JwtEncoder jwtEncoder,
            AppProperties props, Clock clock) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
        this.props = props;
        this.clock = clock;
        this.timingDummyHash = passwordEncoder.encode("timing-dummy");
    }

    @Transactional(readOnly = true)
    public LoginResponse login(String email, String password) {
        AppUser user = users.findByEmailIgnoreCase(email.trim()).orElse(null);
        if (user == null) {
            passwordEncoder.matches(password, timingDummyHash);
            throw new BadCredentialsException("unknown email");
        }
        if (!passwordEncoder.matches(password, user.getPasswordHash()) || !user.isActive()) {
            throw new BadCredentialsException("wrong password or inactive account");
        }

        Instant now = clock.instant();
        Instant expiresAt = now.plus(props.jwt().ttl());
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("quaydesk")
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .claim("name", user.getFullName())
                .claim("email", user.getEmail())
                .claim("roles", List.of(user.getRole().name()))
                .build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
        return new LoginResponse(token, expiresAt, profileOf(user));
    }

    @Transactional(readOnly = true)
    public Profile profile(long userId) {
        return users.findById(userId).map(AuthService::profileOf)
                .orElseThrow(() -> new BadCredentialsException("user no longer exists"));
    }

    private static Profile profileOf(AppUser user) {
        return new Profile(user.getId(), user.getEmail(), user.getFullName(), user.getRole());
    }
}
