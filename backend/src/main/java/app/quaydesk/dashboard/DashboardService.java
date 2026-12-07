package app.quaydesk.dashboard;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import app.quaydesk.auth.AuthUser;
import app.quaydesk.dashboard.DashboardView.AgentLoad;
import app.quaydesk.dashboard.DashboardView.AttentionItem;
import app.quaydesk.dashboard.DashboardView.Kpis;
import app.quaydesk.dashboard.DashboardView.Slice;
import app.quaydesk.dashboard.DashboardView.Window;
import app.quaydesk.ticket.Priority;
import app.quaydesk.ticket.SlaState;
import app.quaydesk.ticket.Ticket;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read-only aggregates for the dashboard, written as plain SQL because that is what they are. */
@Service
public class DashboardService {

    static final int TREND_DAYS = 30;
    private static final String ACTIVE = "status in ('NEW', 'OPEN', 'PENDING')";

    private final NamedParameterJdbcTemplate jdbc;
    private final DailyStatsService dailyStats;
    private final Clock clock;

    public DashboardService(NamedParameterJdbcTemplate jdbc, DailyStatsService dailyStats, Clock clock) {
        this.jdbc = jdbc;
        this.dailyStats = dailyStats;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public DashboardView build(AuthUser user) {
        Instant now = clock.instant();
        return new DashboardView(kpis(user, now), trend(now), openByPriority(), openByCategory(), workload(now),
                dueSoonest(now), now);
    }

    private Kpis kpis(AuthUser user, Instant now) {
        var params = new MapSqlParameterSource("me", user.id()).addValue("now", Timestamp.from(now));
        var counts = jdbc.queryForMap("""
                select
                  count(*) filter (where %1$s) as open_total,
                  count(*) filter (where %1$s and assignee_id is null) as unassigned,
                  count(*) filter (where %1$s and (sla_breached or due_at <= :now)) as breached,
                  count(*) filter (where %1$s and assignee_id = :me) as mine
                from ticket
                """.formatted(ACTIVE), params);

        // "At risk" uses the same rule as the ticket list, so the numbers always agree.
        long atRisk = jdbc.query("""
                select priority, due_at from ticket
                where %s and not sla_breached and due_at > :now
                """.formatted(ACTIVE), params,
                (rs, i) -> SlaState.isAtRisk(Priority.ofLevel(rs.getInt(1)), rs.getTimestamp(2).toInstant(), now))
                .stream().filter(Boolean::booleanValue).count();

        return new Kpis(
                ((Number) counts.get("open_total")).longValue(),
                ((Number) counts.get("unassigned")).longValue(),
                ((Number) counts.get("breached")).longValue(),
                atRisk,
                ((Number) counts.get("mine")).longValue(),
                window(now.minus(Duration.ofDays(30)), now),
                window(now.minus(Duration.ofDays(60)), now.minus(Duration.ofDays(30))));
    }

    private Window window(Instant from, Instant to) {
        return jdbc.queryForObject("""
                select count(*) as resolved,
                       count(*) filter (where resolved_at <= due_at) as within_sla,
                       percentile_cont(0.5) within group (order by extract(epoch from resolved_at - created_at))
                         as median_seconds
                from ticket where resolved_at >= :from and resolved_at < :to
                """, new MapSqlParameterSource("from", Timestamp.from(from)).addValue("to", Timestamp.from(to)),
                (rs, i) -> {
                    long resolved = rs.getLong("resolved");
                    if (resolved == 0) {
                        return new Window(0, null, null);
                    }
                    double compliance = Math.round(rs.getLong("within_sla") * 1000.0 / resolved) / 10.0;
                    double medianHours = Math.round(rs.getDouble("median_seconds") / 360.0) / 10.0;
                    return new Window(resolved, compliance, medianHours);
                });
    }

    /** Last 30 days: finished days come from the nightly snapshot, today is computed live. */
    private List<DayStats> trend(Instant now) {
        LocalDate today = LocalDate.ofInstant(now, ZoneOffset.UTC);
        LocalDate first = today.minusDays(TREND_DAYS - 1);
        Map<LocalDate, DayStats> stored = dailyStats.stored(first, today.minusDays(1)).stream()
                .collect(Collectors.toMap(DayStats::day, Function.identity()));
        List<DayStats> days = new ArrayList<>(TREND_DAYS);
        for (LocalDate day = first; !day.isAfter(today); day = day.plusDays(1)) {
            DayStats snapshot = stored.get(day);
            days.add(snapshot != null ? snapshot : dailyStats.compute(day));
        }
        return days;
    }

    private List<Slice> openByPriority() {
        return jdbc.query("""
                select priority, count(*) from ticket where %s group by priority order by priority desc
                """.formatted(ACTIVE),
                (rs, i) -> new Slice(Priority.ofLevel(rs.getInt(1)).name(), rs.getLong(2)));
    }

    private List<Slice> openByCategory() {
        return jdbc.query("""
                select category, count(*) from ticket where %s group by category order by count(*) desc
                """.formatted(ACTIVE),
                (rs, i) -> new Slice(rs.getString(1), rs.getLong(2)));
    }

    private List<AgentLoad> workload(Instant now) {
        return jdbc.query("""
                select u.id, u.full_name,
                  count(t.id) filter (where t.%1$s) as open,
                  count(t.id) filter (where t.%1$s and (t.sla_breached or t.due_at <= :now)) as breached,
                  count(t.id) filter (where t.resolved_at >= :weekAgo) as resolved7d
                from app_user u
                left join ticket t on t.assignee_id = u.id
                where u.active
                group by u.id, u.full_name
                order by open desc, u.full_name
                """.formatted(ACTIVE),
                new MapSqlParameterSource("now", Timestamp.from(now))
                        .addValue("weekAgo", Timestamp.from(now.minus(Duration.ofDays(7)))),
                (rs, i) -> new AgentLoad(rs.getLong("id"), rs.getString("full_name"), rs.getLong("open"),
                        rs.getLong("breached"), rs.getLong("resolved7d")));
    }

    private List<AttentionItem> dueSoonest(Instant now) {
        return jdbc.query("""
                select t.id, t.subject, c.name as customer, t.priority, t.created_at, t.due_at, t.sla_breached,
                       u.full_name as assignee
                from ticket t
                join customer c on c.id = t.customer_id
                left join app_user u on u.id = t.assignee_id
                where t.%s
                order by t.due_at
                limit 6
                """.formatted(ACTIVE),
                (rs, i) -> {
                    Instant due = rs.getTimestamp("due_at").toInstant();
                    Priority priority = Priority.ofLevel(rs.getInt("priority"));
                    SlaState state = rs.getBoolean("sla_breached") || !due.isAfter(now) ? SlaState.BREACHED
                            : SlaState.isAtRisk(priority, due, now) ? SlaState.AT_RISK : SlaState.ON_TRACK;
                    return new AttentionItem(rs.getLong("id"), Ticket.reference(rs.getLong("id")),
                            rs.getString("subject"), rs.getString("customer"), priority,
                            rs.getTimestamp("created_at").toInstant(), due, rs.getString("assignee"), state);
                });
    }
}
