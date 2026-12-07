package app.quaydesk.ticket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;

import app.quaydesk.common.BusinessRuleException;
import app.quaydesk.customer.Customer;
import app.quaydesk.customer.Tier;
import org.junit.jupiter.api.Test;

class TicketRulesTest {

    private static final Instant T0 = Instant.parse("2026-12-01T09:00:00Z");
    private final Customer customer = new Customer("Fennick Studio", "hello@fennick.example", Tier.STARTER, T0);

    private Ticket ticket(Priority priority) {
        return new Ticket("Week view shows shifts one day late", null, customer, priority, Category.BUG,
                Channel.EMAIL, T0);
    }

    @Test
    void dueDateFollowsPriorityTarget() {
        assertThat(ticket(Priority.URGENT).getDueAt()).isEqualTo(T0.plus(Duration.ofHours(4)));
        assertThat(ticket(Priority.LOW).getDueAt()).isEqualTo(T0.plus(Duration.ofHours(120)));
    }

    @Test
    void raisingPriorityPullsTheDueDateIn() {
        Ticket t = ticket(Priority.LOW);
        t.changePriority(Priority.HIGH, T0.plus(Duration.ofHours(1)));
        assertThat(t.getDueAt()).isEqualTo(T0.plus(Duration.ofHours(24)));
    }

    @Test
    void closedIsFinalAndResolvedCanBeReopened() {
        assertThat(TicketStatus.CLOSED.nextStatuses()).isEmpty();
        assertThat(TicketStatus.RESOLVED.nextStatuses()).containsExactly(TicketStatus.OPEN, TicketStatus.CLOSED);
        assertThat(TicketStatus.NEW.canMoveTo(TicketStatus.CLOSED)).isFalse();
    }

    @Test
    void illegalTransitionIsRejected() {
        Ticket t = ticket(Priority.MEDIUM);
        assertThatThrownBy(() -> t.moveTo(TicketStatus.CLOSED, T0))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("new");
    }

    @Test
    void resolvingLateMarksTheBreachAtTheDueTime() {
        Ticket t = ticket(Priority.URGENT);
        t.moveTo(TicketStatus.OPEN, T0.plus(Duration.ofMinutes(10)));
        t.moveTo(TicketStatus.RESOLVED, T0.plus(Duration.ofHours(5)));
        assertThat(t.isSlaBreached()).isTrue();
        assertThat(t.getBreachedAt()).isEqualTo(t.getDueAt());
        assertThat(SlaState.of(t, T0.plus(Duration.ofHours(6)))).isEqualTo(SlaState.BREACHED);
    }

    @Test
    void reopeningClearsTheResolvedTime() {
        Ticket t = ticket(Priority.MEDIUM);
        t.moveTo(TicketStatus.RESOLVED, T0.plus(Duration.ofHours(2)));
        assertThat(SlaState.of(t, T0.plus(Duration.ofHours(3)))).isEqualTo(SlaState.MET);
        t.moveTo(TicketStatus.OPEN, T0.plus(Duration.ofHours(3)));
        assertThat(t.getResolvedAt()).isNull();
    }

    @Test
    void atRiskWhenLessThanAFifthOfTheTargetIsLeft() {
        Ticket high = ticket(Priority.HIGH); // 24h target, warning window 4.8h
        assertThat(SlaState.of(high, T0.plus(Duration.ofHours(19)))).isEqualTo(SlaState.ON_TRACK);
        assertThat(SlaState.of(high, T0.plus(Duration.ofHours(20)))).isEqualTo(SlaState.AT_RISK);

        Ticket urgent = ticket(Priority.URGENT); // 4h target, warning window never below 1h
        assertThat(SlaState.of(urgent, T0.plus(Duration.ofMinutes(170)))).isEqualTo(SlaState.ON_TRACK);
        assertThat(SlaState.of(urgent, T0.plus(Duration.ofMinutes(190)))).isEqualTo(SlaState.AT_RISK);
    }

    @Test
    void referencesRoundTrip() {
        assertThat(Ticket.reference(42)).isEqualTo("QD-1042");
        assertThat(Ticket.idFromReference("QD-1042")).contains(42L);
        assertThat(Ticket.idFromReference("qd1042")).contains(42L);
        assertThat(Ticket.idFromReference("1042")).contains(42L);
        assertThat(Ticket.idFromReference("42")).isEmpty();
        assertThat(Ticket.idFromReference("timesheet")).isEmpty();
    }
}
