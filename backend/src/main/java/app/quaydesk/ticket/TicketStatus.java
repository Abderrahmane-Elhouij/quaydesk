package app.quaydesk.ticket;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

public enum TicketStatus {
    NEW("New"),
    OPEN("Open"),
    /** Waiting on the customer. */
    PENDING("Pending"),
    RESOLVED("Resolved"),
    /** Final. Resolved tickets are closed automatically after a grace period. */
    CLOSED("Closed");

    public static final Set<TicketStatus> ACTIVE = EnumSet.of(NEW, OPEN, PENDING);

    private final String label;

    TicketStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public boolean isActive() {
        return ACTIVE.contains(this);
    }

    public boolean canMoveTo(TicketStatus next) {
        return switch (this) {
            case NEW -> next == OPEN || next == PENDING || next == RESOLVED;
            case OPEN -> next == PENDING || next == RESOLVED;
            case PENDING -> next == OPEN || next == RESOLVED;
            case RESOLVED -> next == OPEN || next == CLOSED;
            case CLOSED -> false;
        };
    }

    public List<TicketStatus> nextStatuses() {
        return Arrays.stream(values()).filter(this::canMoveTo).toList();
    }
}
