package app.quaydesk.ticket;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import app.quaydesk.auth.AuthUser;
import app.quaydesk.common.BadInputException;
import app.quaydesk.common.BusinessRuleException;
import app.quaydesk.common.NotFoundException;
import app.quaydesk.common.PageResponse;
import app.quaydesk.common.UserRef;
import app.quaydesk.customer.Customer;
import app.quaydesk.customer.CustomerRepository;
import app.quaydesk.ticket.TicketDtos.ActivityView;
import app.quaydesk.ticket.TicketDtos.CreateTicketRequest;
import app.quaydesk.ticket.TicketDtos.CustomerRef;
import app.quaydesk.ticket.TicketDtos.Permissions;
import app.quaydesk.ticket.TicketDtos.TicketDetail;
import app.quaydesk.ticket.TicketDtos.TicketSummary;
import app.quaydesk.ticket.TicketDtos.UpdateTicketRequest;
import app.quaydesk.user.AppUser;
import app.quaydesk.user.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ticket use cases and the ownership rules behind them:
 * leads (ADMIN) can change anything; agents can change tickets assigned to them,
 * pick up unassigned ones and release their own.
 */
@Service
public class TicketService {

    static final Set<String> SORTABLE = Set.of("createdAt", "updatedAt", "dueAt", "priority", "id");
    static final int EXPORT_LIMIT = 5000;

    private final TicketRepository tickets;
    private final TicketActivityRepository activity;
    private final CustomerRepository customers;
    private final UserRepository users;
    private final Clock clock;

    public TicketService(TicketRepository tickets, TicketActivityRepository activity, CustomerRepository customers,
            UserRepository users, Clock clock) {
        this.tickets = tickets;
        this.activity = activity;
        this.customers = customers;
        this.users = users;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<TicketSummary> search(TicketFilter filter, Pageable pageable) {
        Instant now = clock.instant();
        Pageable stable = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), stableSort(pageable.getSort()));
        return PageResponse.of(tickets.findAll(TicketSpecifications.matching(filter, now), stable),
                t -> TicketSummary.of(t, now));
    }

    @Transactional(readOnly = true)
    public List<TicketSummary> export(TicketFilter filter, Sort sort) {
        Instant now = clock.instant();
        Pageable firstRows = PageRequest.of(0, EXPORT_LIMIT, stableSort(sort));
        return tickets.findAll(TicketSpecifications.matching(filter, now), firstRows).getContent().stream()
                .map(t -> TicketSummary.of(t, now))
                .toList();
    }

    @Transactional(readOnly = true)
    public TicketDetail get(long id, AuthUser user) {
        return detail(load(id), user);
    }

    @Transactional
    public TicketDetail create(CreateTicketRequest request, AuthUser actor) {
        Customer customer = customers.findById(request.customerId())
                .orElseThrow(() -> new NotFoundException("Customer", request.customerId()));
        Channel channel = request.channel() == null ? Channel.PORTAL : request.channel();
        Instant now = clock.instant();
        Ticket ticket = tickets.save(new Ticket(request.subject().trim(), blankToNull(request.description()),
                customer, request.priority(), request.category(), channel, now));
        record(ticket, actor, ActivityType.CREATED, "Logged by " + actor.name() + ", received via " + channel.label());

        if (request.assigneeId() != null) {
            AppUser assignee = activeUser(request.assigneeId());
            if (!actor.isAdmin() && assignee.getId() != actor.id()) {
                throw new AccessDeniedException("Agents can only assign new tickets to themselves");
            }
            assign(ticket, assignee, actor);
        }
        return detail(ticket, actor);
    }

    @Transactional
    public TicketDetail update(long id, UpdateTicketRequest request, AuthUser actor) {
        Ticket ticket = load(id);
        if (!permissions(ticket, actor).canEdit()) {
            throw new AccessDeniedException(ticket.getStatus() == TicketStatus.CLOSED
                    ? "Closed tickets are read-only"
                    : "Only the assignee or a lead can change this ticket");
        }
        Instant now = clock.instant();

        if (request.priority() != null && request.priority() != ticket.getPriority()) {
            Priority before = ticket.getPriority();
            ticket.changePriority(request.priority(), now);
            record(ticket, actor, ActivityType.PRIORITY,
                    "Priority changed from " + before.label() + " to " + request.priority().label());
        }
        if (request.status() != null && request.status() != ticket.getStatus()) {
            TicketStatus before = ticket.getStatus();
            boolean wasBreached = ticket.isSlaBreached();
            ticket.moveTo(request.status(), now);
            record(ticket, actor, ActivityType.STATUS,
                    "Status changed from " + before.label() + " to " + request.status().label());
            if (!wasBreached && ticket.isSlaBreached()) {
                record(ticket, null, ActivityType.SLA, slaMissedMessage(ticket.getPriority()));
            }
        }
        return detail(ticket, actor);
    }

    @Transactional
    public TicketDetail changeAssignee(long id, Long userId, AuthUser actor) {
        Ticket ticket = load(id);
        if (!ticket.getStatus().isActive()) {
            throw new BusinessRuleException("Resolved and closed tickets keep their assignee");
        }
        AppUser target = userId == null ? null : activeUser(userId);
        if (!actor.isAdmin()) {
            boolean claiming = target != null && target.getId() == actor.id() && ticket.getAssignee() == null;
            boolean releasing = target == null && ticket.isAssignedTo(actor.id());
            if (!claiming && !releasing) {
                throw new AccessDeniedException(
                        "Agents can pick up unassigned tickets or release their own; only a lead can reassign");
            }
        }
        boolean unchanged = target == null ? ticket.getAssignee() == null : ticket.isAssignedTo(target.getId());
        if (!unchanged) {
            assign(ticket, target, actor);
        }
        return detail(ticket, actor);
    }

    @Transactional
    public TicketDetail comment(long id, String message, AuthUser actor) {
        Ticket ticket = load(id);
        if (ticket.getStatus() == TicketStatus.CLOSED) {
            throw new BusinessRuleException("Closed tickets are read-only");
        }
        record(ticket, actor, ActivityType.COMMENT, message.trim());
        ticket.touch(clock.instant());
        return detail(ticket, actor);
    }

    /** Called when someone is deactivated: their active tickets go back to the queue. */
    @Transactional
    public int releaseOpenTicketsOf(AppUser user, AuthUser actor) {
        List<Ticket> held = tickets.findAssigned(user, TicketStatus.ACTIVE);
        Instant now = clock.instant();
        for (Ticket ticket : held) {
            ticket.assign(null, now);
            record(ticket, actor, ActivityType.ASSIGNMENT,
                    "Back in the queue: " + user.getFullName() + " was deactivated");
        }
        return held.size();
    }

    public static String slaMissedMessage(Priority priority) {
        return "Resolution target missed (" + priority.label().toLowerCase() + " priority, "
                + priority.resolutionTarget().toHours() + " hours)";
    }

    private void assign(Ticket ticket, AppUser target, AuthUser actor) {
        TicketStatus before = ticket.getStatus();
        ticket.assign(target, clock.instant());
        String message;
        if (target == null) {
            message = actor.name() + " put this ticket back in the queue";
        } else if (target.getId() == actor.id()) {
            message = actor.name() + " picked up this ticket";
        } else {
            message = "Assigned to " + target.getFullName();
        }
        record(ticket, actor, ActivityType.ASSIGNMENT, message);
        if (before != ticket.getStatus()) {
            record(ticket, actor, ActivityType.STATUS,
                    "Status changed from " + before.label() + " to " + ticket.getStatus().label());
        }
    }

    private void record(Ticket ticket, AuthUser actor, ActivityType type, String message) {
        AppUser author = actor == null ? null : users.getReferenceById(actor.id());
        activity.save(new TicketActivity(ticket, author, type, message, clock.instant()));
    }

    private TicketDetail detail(Ticket t, AuthUser user) {
        List<ActivityView> timeline = activity.findTimeline(t.getId()).stream().map(ActivityView::of).toList();
        Permissions permissions = permissions(t, user);
        List<TicketStatus> next = permissions.canEdit() ? t.getStatus().nextStatuses() : List.of();
        return new TicketDetail(t.getId(), t.getReference(), t.getSubject(), t.getDescription(),
                CustomerRef.of(t.getCustomer()), t.getCustomer().getContactEmail(), t.getStatus(), t.getPriority(),
                t.getCategory(), t.getChannel(), UserRef.of(t.getAssignee()), t.getCreatedAt(), t.getUpdatedAt(),
                t.getDueAt(), t.getResolvedAt(), t.getBreachedAt(), SlaState.of(t, clock.instant()), next,
                permissions, timeline);
    }

    static Permissions permissions(Ticket t, AuthUser user) {
        boolean active = t.getStatus().isActive();
        boolean mine = t.isAssignedTo(user.id());
        boolean notClosed = t.getStatus() != TicketStatus.CLOSED;
        return new Permissions(
                notClosed && (user.isAdmin() || mine),
                notClosed,
                active && t.getAssignee() == null,
                active && mine,
                active && user.isAdmin());
    }

    private Ticket load(long id) {
        return tickets.findDetailed(id).orElseThrow(() -> new NotFoundException("Ticket", Ticket.reference(id)));
    }

    private AppUser activeUser(long id) {
        AppUser user = users.findById(id).orElseThrow(() -> new NotFoundException("User", id));
        if (!user.isActive()) {
            throw new BusinessRuleException(user.getFullName() + " is deactivated and cannot take tickets");
        }
        return user;
    }

    private static Sort stableSort(Sort requested) {
        Sort sort = requested.isUnsorted() ? Sort.by(Sort.Direction.DESC, "createdAt") : requested;
        for (Sort.Order order : sort) {
            if (!SORTABLE.contains(order.getProperty())) {
                throw new BadInputException("Cannot sort by '" + order.getProperty() + "'. Use one of " + SORTABLE);
            }
        }
        return sort.getOrderFor("id") == null ? sort.and(Sort.by(Sort.Direction.DESC, "id")) : sort;
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.trim();
    }
}
