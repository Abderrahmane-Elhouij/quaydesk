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
import app.quaydesk.ticket.TicketStatus;
import org.springframework.data.domain.PageRequest;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Order(3) // the order they are listed on the Jobs page
public class AutoCloseJob implements BackgroundJob {

    static final int CHUNK = 200;

    private final TicketRepository tickets;
    private final TicketActivityRepository activity;
    private final AppProperties props;
    private final Clock clock;

    public AutoCloseJob(TicketRepository tickets, TicketActivityRepository activity, AppProperties props, Clock clock) {
        this.tickets = tickets;
        this.activity = activity;
        this.props = props;
        this.clock = clock;
    }

    @Override
    public String name() {
        return "auto-close";
    }

    @Override
    public String title() {
        return "Auto-close resolved tickets";
    }

    @Override
    public String description() {
        return "Closes tickets that have stayed resolved for " + props.jobs().autoCloseAfter().toDays()
                + " days without the customer coming back.";
    }

    @Override
    public String cron() {
        return props.jobs().autoCloseCron();
    }

    @Override
    @Transactional
    public JobOutcome execute() {
        Instant now = clock.instant();
        Instant cutoff = now.minus(props.jobs().autoCloseAfter());
        String note = "Closed automatically after " + props.jobs().autoCloseAfter().toDays() + " days in Resolved";
        int closed = 0;
        List<Ticket> chunk;
        do {
            chunk = tickets.findInStatusResolvedBefore(TicketStatus.RESOLVED, cutoff, PageRequest.of(0, CHUNK));
            for (Ticket ticket : chunk) {
                ticket.moveTo(TicketStatus.CLOSED, now);
                activity.save(new TicketActivity(ticket, null, ActivityType.SYSTEM, note, now));
                closed++;
            }
            tickets.flush();
        } while (chunk.size() == CHUNK);

        return new JobOutcome(closed, closed == 0 ? "Nothing to close" : "Closed " + closed + " tickets");
    }
}
