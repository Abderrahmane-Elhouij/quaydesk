package app.quaydesk.ticket;

import java.time.Instant;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import app.quaydesk.common.BusinessRuleException;
import app.quaydesk.customer.Customer;
import app.quaydesk.user.AppUser;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;

@Entity
public class Ticket {

    /** Public references start at QD-1001 rather than QD-1. */
    public static final long REFERENCE_OFFSET = 1000;
    private static final Pattern REFERENCE = Pattern.compile("(?i)^(?:qd-?)?(\\d{1,9})$");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String subject;

    private String description;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id")
    private Customer customer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assignee_id")
    private AppUser assignee;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TicketStatus status;

    @Column(nullable = false)
    private Priority priority;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Category category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Channel channel;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "due_at", nullable = false)
    private Instant dueAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "sla_breached", nullable = false)
    private boolean slaBreached;

    @Column(name = "breached_at")
    private Instant breachedAt;

    protected Ticket() {
    }

    public Ticket(String subject, String description, Customer customer, Priority priority, Category category,
            Channel channel, Instant createdAt) {
        this.subject = subject;
        this.description = description;
        this.customer = customer;
        this.priority = priority;
        this.category = category;
        this.channel = channel;
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
        this.status = TicketStatus.NEW;
        this.dueAt = createdAt.plus(priority.resolutionTarget());
    }

    public static String reference(long id) {
        return "QD-" + (id + REFERENCE_OFFSET);
    }

    /** "QD-1042", "qd1042" or "1042" all point at ticket id 42. */
    public static Optional<Long> idFromReference(String text) {
        Matcher m = REFERENCE.matcher(text.trim());
        if (!m.matches()) {
            return Optional.empty();
        }
        long number = Long.parseLong(m.group(1));
        return number > REFERENCE_OFFSET ? Optional.of(number - REFERENCE_OFFSET) : Optional.empty();
    }

    public void moveTo(TicketStatus next, Instant now) {
        if (!status.canMoveTo(next)) {
            throw new BusinessRuleException(
                    "A ticket that is " + status.label().toLowerCase() + " cannot be moved to " + next.label().toLowerCase());
        }
        if (next == TicketStatus.RESOLVED) {
            resolvedAt = now;
            if (now.isAfter(dueAt)) {
                markBreached();
            }
        } else if (status == TicketStatus.RESOLVED && next == TicketStatus.OPEN) {
            resolvedAt = null; // reopened
        }
        status = next;
        updatedAt = now;
    }

    /** The target is always measured from creation, so raising the priority can make a ticket overdue at once. */
    public void changePriority(Priority next, Instant now) {
        priority = next;
        dueAt = createdAt.plus(next.resolutionTarget());
        updatedAt = now;
    }

    public void assign(AppUser user, Instant now) {
        assignee = user;
        if (user != null && status == TicketStatus.NEW) {
            status = TicketStatus.OPEN;
        }
        updatedAt = now;
    }

    /** @return true if the flag was newly set */
    public boolean markBreached() {
        if (slaBreached) {
            return false;
        }
        slaBreached = true;
        breachedAt = dueAt;
        return true;
    }

    public void touch(Instant now) {
        updatedAt = now;
    }

    public boolean isAssignedTo(long userId) {
        return assignee != null && assignee.getId() == userId;
    }

    public Long getId() {
        return id;
    }

    public String getReference() {
        return id == null ? null : reference(id);
    }

    public String getSubject() {
        return subject;
    }

    public String getDescription() {
        return description;
    }

    public Customer getCustomer() {
        return customer;
    }

    public AppUser getAssignee() {
        return assignee;
    }

    public TicketStatus getStatus() {
        return status;
    }

    public Priority getPriority() {
        return priority;
    }

    public Category getCategory() {
        return category;
    }

    public Channel getChannel() {
        return channel;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getDueAt() {
        return dueAt;
    }

    public Instant getResolvedAt() {
        return resolvedAt;
    }

    public boolean isSlaBreached() {
        return slaBreached;
    }

    public Instant getBreachedAt() {
        return breachedAt;
    }
}
