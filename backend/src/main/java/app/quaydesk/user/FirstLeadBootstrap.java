package app.quaydesk.user;

import java.time.Clock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * There is no public sign-up. When the database has no users at all (demo data turned off),
 * the first support lead is created from FIRST_LEAD_EMAIL and FIRST_LEAD_PASSWORD.
 */
@Component
@Order(15)
public class FirstLeadBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(FirstLeadBootstrap.class);

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final String email;
    private final String password;

    public FirstLeadBootstrap(UserRepository users, PasswordEncoder passwordEncoder, Clock clock,
            @Value("${app.first-lead.email:}") String email, @Value("${app.first-lead.password:}") String password) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
        this.email = email;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (users.count() > 0) {
            return;
        }
        if (email.isBlank() || password.length() < 8) {
            log.warn("No users yet. Set FIRST_LEAD_EMAIL and FIRST_LEAD_PASSWORD (8+ characters) to create the first lead.");
            return;
        }
        users.save(new AppUser(email.trim().toLowerCase(), "Support lead", passwordEncoder.encode(password), Role.ADMIN,
                clock.instant()));
        log.info("Created the first support lead: {}", email);
    }
}
