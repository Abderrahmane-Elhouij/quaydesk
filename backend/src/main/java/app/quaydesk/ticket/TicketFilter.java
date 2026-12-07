package app.quaydesk.ticket;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;

/**
 * Query-string filters for the ticket list. Lists accept repeated or comma-separated values,
 * e.g. {@code ?status=NEW,OPEN&priority=URGENT}.
 */
public record TicketFilter(
        String q,
        List<TicketStatus> status,
        List<Priority> priority,
        List<Category> category,
        Long assigneeId,
        Boolean unassigned,
        Long customerId,
        Boolean breached,
        /** OVERDUE: still open and past due. AT_RISK: still open and close to the due time. */
        Due due,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate createdFrom,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate createdTo) {

    public enum Due { OVERDUE, AT_RISK }
}
