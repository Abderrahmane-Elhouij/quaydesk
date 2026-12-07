package app.quaydesk.dashboard;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class DailyStatsService {

    private final NamedParameterJdbcTemplate jdbc;
    private final Clock clock;

    public DailyStatsService(NamedParameterJdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public DayStats compute(LocalDate day) {
        var params = new MapSqlParameterSource()
                .addValue("start", Timestamp.from(day.atStartOfDay(ZoneOffset.UTC).toInstant()))
                .addValue("end", Timestamp.from(day.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant()));
        return jdbc.queryForObject("""
                select
                  (select count(*) from ticket where created_at >= :start and created_at < :end) as created,
                  (select count(*) from ticket where resolved_at >= :start and resolved_at < :end) as resolved,
                  (select count(*) from ticket where breached_at >= :start and breached_at < :end) as breached,
                  (select count(*) from ticket
                    where created_at < :end and (resolved_at is null or resolved_at >= :end)) as backlog,
                  (select round(avg(extract(epoch from resolved_at - created_at)) / 60)::int from ticket
                    where resolved_at >= :start and resolved_at < :end) as avg_minutes
                """, params, (rs, i) -> new DayStats(day, rs.getInt("created"), rs.getInt("resolved"),
                rs.getInt("breached"), rs.getInt("backlog"), (Integer) rs.getObject("avg_minutes", Integer.class)));
    }

    public void store(DayStats s) {
        jdbc.update("""
                insert into daily_stats (day, created, resolved, breached, backlog, avg_resolution_minutes, computed_at)
                values (:day, :created, :resolved, :breached, :backlog, :avg, :at)
                on conflict (day) do update set
                  created = excluded.created, resolved = excluded.resolved, breached = excluded.breached,
                  backlog = excluded.backlog, avg_resolution_minutes = excluded.avg_resolution_minutes,
                  computed_at = excluded.computed_at
                """, new MapSqlParameterSource()
                .addValue("day", s.day())
                .addValue("created", s.created())
                .addValue("resolved", s.resolved())
                .addValue("breached", s.breached())
                .addValue("backlog", s.backlog())
                .addValue("avg", s.avgResolutionMinutes())
                .addValue("at", Timestamp.from(clock.instant())));
    }

    public Optional<LocalDate> lastStoredDay() {
        return Optional.ofNullable(jdbc.getJdbcTemplate().queryForObject(
                "select max(day) from daily_stats", LocalDate.class));
    }

    public List<DayStats> stored(LocalDate from, LocalDate to) {
        return jdbc.query("""
                select day, created, resolved, breached, backlog, avg_resolution_minutes
                from daily_stats where day between :from and :to order by day
                """, new MapSqlParameterSource().addValue("from", from).addValue("to", to),
                (rs, i) -> new DayStats(rs.getObject("day", LocalDate.class), rs.getInt("created"),
                        rs.getInt("resolved"), rs.getInt("breached"), rs.getInt("backlog"),
                        (Integer) rs.getObject("avg_resolution_minutes", Integer.class)));
    }
}
