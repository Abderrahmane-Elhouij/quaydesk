package app.quaydesk.demo;

import app.quaydesk.config.AppProperties;
import app.quaydesk.jobs.BackgroundJob;
import app.quaydesk.jobs.DailyStatsJob;
import app.quaydesk.jobs.SlaMonitorJob;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Only on the public demo: puts everything back to the starting state on a schedule. */
@Component
@Order(4)
@ConditionalOnExpression("'${app.demo.reset-cron:}' != '' and '${app.demo.seed:false}' == 'true'")
public class DemoResetJob implements BackgroundJob {

    private final DemoDataSeeder seeder;
    private final DailyStatsJob dailyStats;
    private final SlaMonitorJob slaMonitor;
    private final AppProperties props;

    public DemoResetJob(DemoDataSeeder seeder, DailyStatsJob dailyStats, SlaMonitorJob slaMonitor,
            AppProperties props) {
        this.seeder = seeder;
        this.dailyStats = dailyStats;
        this.slaMonitor = slaMonitor;
        this.props = props;
    }

    @Override
    public String name() {
        return "demo-reset";
    }

    @Override
    public String title() {
        return "Demo reset";
    }

    @Override
    public String description() {
        return "Public demo only: replaces all tickets, customers and people with fresh demo data dated "
                + "relative to today, so visitors always start from the same place.";
    }

    @Override
    public String cron() {
        return props.demo().resetCron();
    }

    @Override
    public JobOutcome execute() {
        int tickets = seeder.reset();
        dailyStats.execute();
        slaMonitor.execute();
        return new JobOutcome(tickets, "Reset to " + tickets + " demo tickets");
    }
}
