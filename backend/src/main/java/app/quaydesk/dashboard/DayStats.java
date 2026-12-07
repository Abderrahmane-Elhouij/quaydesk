package app.quaydesk.dashboard;

import java.time.LocalDate;

/**
 * Throughput for one UTC day. {@code backlog} is the number of tickets still unresolved at the end of the day.
 */
public record DayStats(LocalDate day, int created, int resolved, int breached, int backlog,
        Integer avgResolutionMinutes) {
}
