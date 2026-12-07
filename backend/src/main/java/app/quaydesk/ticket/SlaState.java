package app.quaydesk.ticket;

import java.time.Duration;
import java.time.Instant;

public enum SlaState {
    ON_TRACK,
    /** Less than a fifth of the resolution target left (never less than one hour). */
    AT_RISK,
    BREACHED,
    /** Resolved within the target. */
    MET;

    private static final Duration MIN_WARNING = Duration.ofHours(1);

    public static SlaState of(Ticket ticket, Instant now) {
        if (ticket.isSlaBreached()) {
            return BREACHED;
        }
        if (ticket.getResolvedAt() != null) {
            return ticket.getResolvedAt().isAfter(ticket.getDueAt()) ? BREACHED : MET;
        }
        if (!now.isBefore(ticket.getDueAt())) {
            return BREACHED; // overdue, the SLA monitor just has not flagged it yet
        }
        return isAtRisk(ticket.getPriority(), ticket.getDueAt(), now) ? AT_RISK : ON_TRACK;
    }

    /** For a ticket that is still open and not yet overdue. */
    public static boolean isAtRisk(Priority priority, Instant dueAt, Instant now) {
        return Duration.between(now, dueAt).compareTo(warningWindow(priority)) <= 0;
    }

    public static Duration warningWindow(Priority priority) {
        Duration warning = priority.resolutionTarget().dividedBy(5);
        return warning.compareTo(MIN_WARNING) < 0 ? MIN_WARNING : warning;
    }
}
