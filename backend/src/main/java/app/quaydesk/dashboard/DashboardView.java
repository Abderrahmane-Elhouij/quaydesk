package app.quaydesk.dashboard;

import java.time.Instant;
import java.util.List;

import app.quaydesk.ticket.Priority;
import app.quaydesk.ticket.SlaState;

public record DashboardView(
        Kpis kpis,
        List<DayStats> trend,
        List<Slice> openByPriority,
        List<Slice> openByCategory,
        List<AgentLoad> workload,
        List<AttentionItem> dueSoonest,
        Instant generatedAt) {

    public record Kpis(
            long openTickets,
            long unassigned,
            long breachedOpen,
            long atRisk,
            long myOpen,
            Window last30Days,
            Window previous30Days) {
    }

    /** Resolution metrics for tickets resolved inside a time window. */
    public record Window(long resolved, Double slaCompliancePct, Double medianResolutionHours) {
    }

    public record Slice(String key, long count) {
    }

    public record AgentLoad(Long id, String name, long open, long breached, long resolved7d) {
    }

    public record AttentionItem(Long id, String reference, String subject, String customer, Priority priority,
            Instant createdAt, Instant dueAt, String assignee, SlaState slaState) {
    }
}
