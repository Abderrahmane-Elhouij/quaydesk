package app.quaydesk.jobs;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import app.quaydesk.config.AppProperties;
import app.quaydesk.ticket.ActivityType;
import app.quaydesk.ticket.Ticket;
import app.quaydesk.ticket.TicketActivity;
import app.quaydesk.ticket.TicketActivityRepository;
import app.quaydesk.ticket.TicketRepository;
import app.quaydesk.ticket.TicketService;
import org.springframework.data.domain.PageRequest;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Order(1) // the order they are listed on the Jobs page
public class SlaMonitorJob implements BackgroundJob {

    static final int CHUNK = 500;

    private final TicketRepository tickets;
    private final TicketActivityRepository activity;
    private final AppProperties props;
    private final Clock clock;

    public SlaMonitorJob(TicketRepository tickets, TicketActivityRepository activity, AppProperties props, Clock clock) {
        this.tickets = tickets;
        this.activity = activity;
        this.props = props;
        this.clock = clock;
    }

    @Override
    public String name() {
        return "sla-monitor";
    }

    @Override
    public String title() {
        return "SLA monitor";
    }

    @Override
    public String description() {
        return "Flags unresolved tickets that went past their resolution target and notes it on each timeline.";
    }

    @Override
    public String cron() {
        return props.jobs().slaMonitorCron();
    }

    @Override
    @Transactional
    public JobOutcome execute() {
        Instant now = clock.instant();
        int flagged = 0;
        List<Ticket> chunk;
        do {
            // flagged rows drop out of the query, so we always read the first page
            chunk = tickets.findOverdueNotFlagged(now, PageRequest.of(0, CHUNK));
            for (Ticket ticket : chunk) {
                if (ticket.markBreached()) {
                    activity.save(new TicketActivity(ticket, null, ActivityType.SLA,
                            TicketService.slaMissedMessage(ticket.getPriority()), ticket.getDueAt()));
                    flagged++;
                }
            }
            tickets.flush();
        } while (chunk.size() == CHUNK);

        return new JobOutcome(flagged, switch (flagged) {
            case 0 -> "No new breaches";
            case 1 -> "Flagged 1 overdue ticket";
            default -> "Flagged " + flagged + " overdue tickets";
        });
    }
}
