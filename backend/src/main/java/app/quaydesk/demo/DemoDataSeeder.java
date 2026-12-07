package app.quaydesk.demo;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import app.quaydesk.config.AppProperties;
import app.quaydesk.customer.Customer;
import app.quaydesk.customer.CustomerRepository;
import app.quaydesk.customer.Tier;
import app.quaydesk.demo.DemoCatalog.Issue;
import app.quaydesk.demo.DemoCatalog.Person;
import app.quaydesk.ticket.ActivityType;
import app.quaydesk.ticket.Category;
import app.quaydesk.ticket.Channel;
import app.quaydesk.ticket.Priority;
import app.quaydesk.ticket.TicketService;
import app.quaydesk.ticket.TicketStatus;
import app.quaydesk.user.AppUser;
import app.quaydesk.user.Role;
import app.quaydesk.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Fills an empty database with about four months of invented service desk history, relative to today,
 * so the dashboard always looks current. Uses a fixed random seed: every fresh start produces the same story.
 * Overdue open tickets are deliberately left unflagged so the SLA monitor has real work on its first run.
 */
@Component
@Order(10)
@ConditionalOnProperty(name = "app.demo.seed", havingValue = "true")
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);
    private static final int DAYS_OF_HISTORY = 120;
    private static final Duration AUTO_CLOSE_AFTER = Duration.ofDays(7);

    private final UserRepository users;
    private final CustomerRepository customers;
    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final boolean resetOnStart;
    private final Duration keepFor;
    private final Map<Category, Deque<Issue>> decks = new EnumMap<>(Category.class);

    public DemoDataSeeder(UserRepository users, CustomerRepository customers, JdbcTemplate jdbc,
            PasswordEncoder passwordEncoder, TransactionTemplate tx, Clock clock, AppProperties props) {
        this.users = users;
        this.customers = customers;
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.tx = tx;
        this.clock = clock;
        this.resetOnStart = props.demo().resetOnStart();
        this.keepFor = props.demo().keepFor();
    }

    @Override
    public void run(ApplicationArguments args) {
        long started = System.currentTimeMillis();
        int tickets;
        if (resetOnStart && isStale()) {
            // Public demo: start from a clean slate with dates relative to today.
            jdbc.execute("truncate table job_run restart identity");
            tickets = reset();
        } else if (resetOnStart) {
            log.info("Demo data: generated less than {} ago, keeping it", keepFor);
            return;
        } else if (users.count() == 0) {
            tickets = tx.execute(status -> seed());
        } else {
            log.info("Demo data: database already has users, nothing to seed");
            return;
        }
        log.info("Demo data: seeded {} tickets in {} ms", tickets, System.currentTimeMillis() - started);
    }

    /**
     * Wipes tickets, customers and people and generates them again, in one transaction.
     * Job history and locks are kept. Used on start-up of the public demo and by the nightly reset job.
     */
    public int reset() {
        return tx.execute(status -> {
            jdbc.execute("truncate table ticket_activity, ticket, daily_stats, customer, app_user restart identity cascade");
            int tickets = seed();
            jdbc.update("""
                    insert into demo_state (id, seeded_at) values (1, ?)
                    on conflict (id) do update set seeded_at = excluded.seeded_at
                    """, Timestamp.from(clock.instant()));
            return tickets;
        });
    }

    private boolean isStale() {
        List<Timestamp> seededAt = jdbc.queryForList("select seeded_at from demo_state where id = 1", Timestamp.class);
        return seededAt.isEmpty() || seededAt.getFirst().toInstant().isBefore(clock.instant().minus(keepFor));
    }

    // ------------------------------------------------------------------ model used while generating

    private record Member(AppUser user, Person person, Instant joined, Instant left) {
        boolean availableAt(Instant from, Instant until) {
            return !from.isBefore(joined) && (left == null || until.isBefore(left));
        }
    }

    private record Event(ActivityType type, AppUser author, String message, Instant at) {
    }

    private static final class Draft {
        long id;
        String subject;
        String description;
        Customer customer;
        Priority priority;
        Category category;
        Channel channel;
        Instant createdAt;
        Instant dueAt;
        Instant resolvedAt;
        AppUser assignee;
        TicketStatus status;
        boolean breached;
        final List<Event> events = new ArrayList<>();
    }

    // ------------------------------------------------------------------ generation

    private int seed() {
        decks.clear();
        Random rnd = new Random(20_261_207L);
        Instant now = clock.instant().truncatedTo(ChronoUnit.MINUTES);
        String hash = passwordEncoder.encode(DemoCatalog.DEMO_PASSWORD);

        List<Member> team = new ArrayList<>();
        for (Person p : DemoCatalog.TEAM) {
            Instant joined = now.minus(Duration.ofDays(p.joinedDaysAgo()));
            AppUser user = new AppUser(p.email(), p.name(), hash, p.admin() ? Role.ADMIN : Role.AGENT, joined);
            user.setActive(p.leftDaysAgo() == null);
            team.add(new Member(users.save(user), p, joined,
                    p.leftDaysAgo() == null ? null : now.minus(Duration.ofDays(p.leftDaysAgo()))));
        }
        Member lead = team.getFirst();

        List<Customer> companies = DemoCatalog.CUSTOMERS.stream()
                .map(c -> customers.save(new Customer(c.name(), c.email(), c.tier(),
                        now.minus(Duration.ofDays(200 + rnd.nextInt(500))))))
                .toList();
        double[] customerWeights = companies.stream()
                .mapToDouble(c -> c.getTier() == Tier.ENTERPRISE ? 3 : c.getTier() == Tier.GROWTH ? 2 : 1)
                .toArray();

        List<Draft> drafts = new ArrayList<>();
        LocalDate today = LocalDate.ofInstant(now, ZoneOffset.UTC);
        for (int back = DAYS_OF_HISTORY - 1; back >= 0; back--) {
            LocalDate day = today.minusDays(back);
            boolean weekend = day.getDayOfWeek() == DayOfWeek.SATURDAY || day.getDayOfWeek() == DayOfWeek.SUNDAY;
            double growth = 1.0 + (DAYS_OF_HISTORY - back) / (double) DAYS_OF_HISTORY * 0.25;
            int count = weekend ? 2 + rnd.nextInt(4) : (int) Math.round((14 + rnd.nextInt(9)) * growth);
            for (int i = 0; i < count; i++) {
                int minute = weekend ? 8 * 60 + rnd.nextInt(12 * 60) : 7 * 60 + rnd.nextInt(11 * 60);
                Instant created = day.atStartOfDay(ZoneOffset.UTC).toInstant().plus(Duration.ofMinutes(minute));
                if (created.isAfter(now)) {
                    continue;
                }
                drafts.add(draft(rnd, created, now, companies, customerWeights, team, lead));
            }
        }
        drafts.sort(Comparator.comparing(d -> d.createdAt));
        for (int i = 0; i < drafts.size(); i++) {
            drafts.get(i).id = i + 1;
        }
        insert(drafts);
        return drafts.size();
    }

    private Draft draft(Random rnd, Instant created, Instant now, List<Customer> companies, double[] customerWeights,
            List<Member> team, Member lead) {
        Draft d = new Draft();
        d.createdAt = created;
        d.customer = companies.get(pick(rnd, customerWeights));
        d.category = Category.values()[pick(rnd, new double[] {22, 28, 25, 13, 12})];
        d.priority = d.category == Category.FEATURE_REQUEST
                ? (rnd.nextDouble() < 0.6 ? Priority.LOW : Priority.MEDIUM)
                : Priority.values()[pick(rnd, new double[] {25, 45, 22, 8})];
        d.channel = Channel.values()[pick(rnd, new double[] {45, 30, 10, 15})];
        Issue issue = nextIssue(d.category, rnd);
        d.subject = issue.subject();
        d.description = issue.description();
        d.dueAt = created.plus(d.priority.resolutionTarget());

        long targetMinutes = d.priority.resolutionTarget().toMinutes();
        Duration pickup = Duration.ofMinutes(Math.max(3, Math.round(targetMinutes * (0.008 + 0.04 * rnd.nextDouble()))));
        double factor = Math.exp(rnd.nextGaussian() * 0.42 - (d.priority == Priority.URGENT ? 0.4 : 0.45));
        if (d.category == Category.FEATURE_REQUEST) {
            factor *= 0.4;
        }
        Duration toResolve = Duration.ofMinutes(Math.max(pickup.toMinutes() + 15, Math.round(targetMinutes * factor)));
        // a few recent low-stakes tickets are stuck waiting on the customer and end up overdue
        boolean stuck = d.priority.level() <= Priority.MEDIUM.level()
                && created.isBefore(now.minus(Duration.ofDays(4))) && created.isAfter(now.minus(Duration.ofDays(12)))
                && rnd.nextDouble() < 0.03;

        Instant assignedAt = created.plus(pickup);
        Instant resolved = stuck ? null : created.plus(toResolve);
        if (resolved != null && resolved.isAfter(now)) {
            resolved = null;
        }
        // a few low-stakes tickets sit in the queue for a while before anyone takes them
        boolean overlooked = resolved == null && d.priority.level() <= Priority.MEDIUM.level() && rnd.nextDouble() < 0.03;
        boolean waitingInQueue = assignedAt.isAfter(now) || overlooked;

        Instant workEnd = resolved != null ? resolved : now;
        Member owner = waitingInQueue ? null : pickOwner(rnd, team, lead, assignedAt, workEnd);
        d.assignee = owner == null ? null : owner.user();
        d.resolvedAt = resolved;

        // --- timeline
        AppUser creator = d.channel == Channel.PHONE ? (owner != null ? owner.user() : lead.user()) : null;
        d.events.add(new Event(ActivityType.CREATED, creator, createdMessage(d), created));

        Instant last = created;
        if (owner != null) {
            boolean selfPicked = owner == lead || rnd.nextDouble() < 0.7;
            AppUser by = selfPicked ? owner.user() : lead.user();
            d.events.add(new Event(ActivityType.ASSIGNMENT, by,
                    selfPicked ? owner.person().name() + " picked up this ticket" : "Assigned to " + owner.person().name(),
                    assignedAt));
            d.events.add(new Event(ActivityType.STATUS, by, "Status changed from New to Open", assignedAt));
            last = assignedAt;

            int notes = pick(rnd, new double[] {35, 45, 20});
            long window = Duration.between(assignedAt, workEnd).toMinutes();
            List<Instant> noteTimes = new ArrayList<>();
            for (int i = 0; i < notes && window > 20; i++) {
                noteTimes.add(assignedAt.plus(Duration.ofMinutes(5 + (long) (rnd.nextDouble() * (window - 10)))));
            }
            noteTimes.sort(Comparator.naturalOrder());
            for (Instant at : noteTimes) {
                d.events.add(new Event(ActivityType.COMMENT, owner.user(),
                        DemoCatalog.WORK_NOTES.get(rnd.nextInt(DemoCatalog.WORK_NOTES.size())), at));
                last = at;
            }
        }

        if (resolved != null) {
            d.breached = resolved.isAfter(d.dueAt);
            if (d.breached) {
                d.events.add(new Event(ActivityType.SLA, null, TicketService.slaMissedMessage(d.priority), d.dueAt));
            }
            List<String> closing = DemoCatalog.RESOLUTION_NOTES.get(d.category);
            Instant noteAt = resolved.minus(Duration.ofMinutes(1 + rnd.nextInt(8)));
            d.events.add(new Event(ActivityType.COMMENT, d.assignee,
                    closing.get(rnd.nextInt(closing.size())), noteAt.isAfter(last) ? noteAt : resolved));
            d.events.add(new Event(ActivityType.STATUS, d.assignee, "Status changed from Open to Resolved", resolved));
            Instant closeAt = resolved.plus(AUTO_CLOSE_AFTER);
            if (closeAt.isBefore(now)) {
                d.status = TicketStatus.CLOSED;
                d.events.add(new Event(ActivityType.SYSTEM, null, "Closed automatically after 7 days in Resolved", closeAt));
            } else {
                d.status = TicketStatus.RESOLVED;
            }
        } else if (owner == null) {
            d.status = TicketStatus.NEW;
        } else if (stuck || rnd.nextDouble() < 0.3) {
            d.status = TicketStatus.PENDING;
            Instant at = last.plus(Duration.ofMinutes(2 + rnd.nextInt(30)));
            d.events.add(new Event(ActivityType.STATUS, owner.user(), "Status changed from Open to Pending",
                    at.isAfter(now) ? now : at));
        } else {
            d.status = TicketStatus.OPEN;
        }
        // Overdue open tickets stay unflagged on purpose: the SLA monitor flags them on startup.
        return d;
    }

    /** Deals subjects from a shuffled deck per category, so repeats are spread out instead of clustered. */
    private Issue nextIssue(Category category, Random rnd) {
        Deque<Issue> deck = decks.computeIfAbsent(category, c -> new ArrayDeque<>());
        if (deck.isEmpty()) {
            List<Issue> shuffled = new ArrayList<>(DemoCatalog.ISSUES.get(category));
            Collections.shuffle(shuffled, rnd);
            deck.addAll(shuffled);
        }
        return deck.poll();
    }

    private Member pickOwner(Random rnd, List<Member> team, Member lead, Instant from, Instant until) {
        if (rnd.nextDouble() < 0.06 && lead.availableAt(from, until)) {
            return lead;
        }
        List<Member> candidates = team.stream()
                .filter(m -> m != lead && m.availableAt(from, until))
                .toList();
        if (candidates.isEmpty()) {
            return lead;
        }
        double[] weights = candidates.stream().mapToDouble(m -> m.person().load()).toArray();
        return candidates.get(pick(rnd, weights));
    }

    private static String createdMessage(Draft d) {
        return switch (d.channel) {
            case EMAIL -> "Received by email from " + d.customer.getContactEmail();
            case PORTAL -> "Submitted through the customer portal";
            case CHAT -> "Opened from a chat conversation";
            case PHONE -> "Logged from a phone call";
        };
    }

    private static int pick(Random rnd, double[] weights) {
        double total = 0;
        for (double w : weights) {
            total += w;
        }
        double r = rnd.nextDouble() * total;
        for (int i = 0; i < weights.length; i++) {
            r -= weights[i];
            if (r < 0) {
                return i;
            }
        }
        return weights.length - 1;
    }

    // ------------------------------------------------------------------ persistence

    private void insert(List<Draft> drafts) {
        jdbc.batchUpdate("""
                insert into ticket (id, subject, description, customer_id, assignee_id, status, priority, category,
                                    channel, created_at, updated_at, due_at, resolved_at, sla_breached, breached_at)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, drafts, 500, (ps, d) -> {
            Instant updated = d.events.stream().map(Event::at).max(Comparator.naturalOrder()).orElse(d.createdAt);
            ps.setLong(1, d.id);
            ps.setString(2, d.subject);
            ps.setString(3, d.description);
            ps.setLong(4, d.customer.getId());
            ps.setObject(5, d.assignee == null ? null : d.assignee.getId());
            ps.setString(6, d.status.name());
            ps.setShort(7, (short) d.priority.level());
            ps.setString(8, d.category.name());
            ps.setString(9, d.channel.name());
            ps.setTimestamp(10, Timestamp.from(d.createdAt));
            ps.setTimestamp(11, Timestamp.from(updated));
            ps.setTimestamp(12, Timestamp.from(d.dueAt));
            ps.setTimestamp(13, d.resolvedAt == null ? null : Timestamp.from(d.resolvedAt));
            ps.setBoolean(14, d.breached);
            ps.setTimestamp(15, d.breached ? Timestamp.from(d.dueAt) : null);
        });
        jdbc.execute("select setval(pg_get_serial_sequence('ticket', 'id'), (select max(id) from ticket))");

        record Row(long ticketId, Event event) {
        }
        List<Row> rows = drafts.stream()
                .flatMap(d -> d.events.stream().map(e -> new Row(d.id, e)))
                .sorted(Comparator.comparing((Row r) -> r.event().at()))
                .toList();
        jdbc.batchUpdate("""
                insert into ticket_activity (ticket_id, author_id, type, message, created_at) values (?, ?, ?, ?, ?)
                """, rows, 1000, (ps, r) -> {
            ps.setLong(1, r.ticketId());
            ps.setObject(2, r.event().author() == null ? null : r.event().author().getId());
            ps.setString(3, r.event().type().name());
            ps.setString(4, r.event().message());
            ps.setTimestamp(5, Timestamp.from(r.event().at()));
        });
    }
}
