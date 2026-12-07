package app.quaydesk.jobs;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import app.quaydesk.config.AppProperties;
import app.quaydesk.dashboard.DailyStatsService;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writes one {@code daily_stats} row per finished day. If the job was down for a while it
 * catches up on every missing day (up to {@value #MAX_CATCH_UP_DAYS} days back).
 */
@Component
@Order(2) // the order they are listed on the Jobs page
public class DailyStatsJob implements BackgroundJob {

    static final int MAX_CATCH_UP_DAYS = 90;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);

    private final DailyStatsService stats;
    private final AppProperties props;
    private final Clock clock;

    public DailyStatsJob(DailyStatsService stats, AppProperties props, Clock clock) {
        this.stats = stats;
        this.props = props;
        this.clock = clock;
    }

    @Override
    public String name() {
        return "daily-stats";
    }

    @Override
    public String title() {
        return "Daily stats";
    }

    @Override
    public String description() {
        return "Snapshots created, resolved and breached counts plus the open backlog for each finished day. "
                + "Feeds the dashboard trend.";
    }

    @Override
    public String cron() {
        return props.jobs().dailyStatsCron();
    }

    @Override
    @Transactional
    public JobOutcome execute() {
        LocalDate yesterday = LocalDate.now(clock.withZone(ZoneOffset.UTC)).minusDays(1);
        LocalDate earliest = yesterday.minusDays(MAX_CATCH_UP_DAYS - 1);
        LocalDate from = stats.lastStoredDay()
                .map(last -> last.plusDays(1))
                .filter(next -> !next.isAfter(yesterday))
                .orElse(yesterday); // up to date: refresh yesterday so late changes are picked up
        if (from.isBefore(earliest)) {
            from = earliest;
        }
        if (stats.lastStoredDay().isEmpty()) {
            from = earliest;
        }

        int days = 0;
        for (LocalDate day = from; !day.isAfter(yesterday); day = day.plusDays(1)) {
            stats.store(stats.compute(day));
            days++;
        }
        String range = days == 1 ? DAY.format(from) : DAY.format(from) + " to " + DAY.format(yesterday);
        return new JobOutcome(days, "Computed " + (days == 1 ? "1 day" : days + " days") + " (" + range + ")");
    }
}
