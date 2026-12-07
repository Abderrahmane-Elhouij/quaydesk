package app.quaydesk.user;

import java.time.Clock;
import java.util.List;
import java.util.Map;

import app.quaydesk.auth.AuthUser;
import app.quaydesk.common.BusinessRuleException;
import app.quaydesk.common.NotFoundException;
import app.quaydesk.ticket.TicketService;
import app.quaydesk.user.UserDtos.CreateUserRequest;
import app.quaydesk.user.UserDtos.DirectoryEntry;
import app.quaydesk.user.UserDtos.UpdateUserRequest;
import app.quaydesk.user.UserDtos.UpdateUserResult;
import app.quaydesk.user.UserDtos.UserView;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final TicketService tickets;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    public UserService(UserRepository users, PasswordEncoder passwordEncoder, TicketService tickets,
            JdbcTemplate jdbc, Clock clock) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.tickets = tickets;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<UserView> list() {
        Map<Long, Long> openByUser = openTicketCounts();
        return users.findAllByOrderByFullNameAsc().stream()
                .map(u -> toView(u, openByUser.getOrDefault(u.getId(), 0L)))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<DirectoryEntry> directory() {
        return users.findAllByOrderByFullNameAsc().stream()
                .map(u -> new DirectoryEntry(u.getId(), u.getFullName(), u.getRole(), u.isActive()))
                .toList();
    }

    @Transactional
    public UserView create(CreateUserRequest request) {
        String email = request.email().trim().toLowerCase();
        if (users.existsByEmailIgnoreCase(email)) {
            throw new BusinessRuleException("Someone on the team already uses " + email);
        }
        AppUser user = users.save(new AppUser(email, request.fullName().trim(),
                passwordEncoder.encode(request.password()), request.role(), clock.instant()));
        return toView(user, 0);
    }

    @Transactional
    public UpdateUserResult update(long id, UpdateUserRequest request, AuthUser actor) {
        AppUser user = users.findById(id).orElseThrow(() -> new NotFoundException("User", id));
        if (user.getId().equals(actor.id())) {
            throw new BusinessRuleException("You cannot change your own role or deactivate yourself");
        }
        int released = 0;
        if (request.role() != null) {
            user.setRole(request.role());
        }
        if (request.active() != null && request.active() != user.isActive()) {
            user.setActive(request.active());
            if (!request.active()) {
                // Nobody should be holding tickets they can no longer work on.
                released = tickets.releaseOpenTicketsOf(user, actor);
            }
        }
        return new UpdateUserResult(toView(user, openTicketCounts().getOrDefault(user.getId(), 0L)), released);
    }

    private Map<Long, Long> openTicketCounts() {
        return jdbc.query("""
                select assignee_id, count(*) from ticket
                where assignee_id is not null and status in ('NEW', 'OPEN', 'PENDING')
                group by assignee_id
                """, rs -> {
            Map<Long, Long> counts = new java.util.HashMap<>();
            while (rs.next()) {
                counts.put(rs.getLong(1), rs.getLong(2));
            }
            return counts;
        });
    }

    private static UserView toView(AppUser u, long openTickets) {
        return new UserView(u.getId(), u.getEmail(), u.getFullName(), u.getRole(), u.isActive(),
                u.getCreatedAt(), openTickets);
    }
}
