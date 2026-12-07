package app.quaydesk.jobs;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** After a restart, catch up on missed daily stats and flag anything that went overdue while we were down. */
@Component
@Order(20)
@ConditionalOnProperty(name = "app.jobs.run-on-startup", havingValue = "true", matchIfMissing = true)
public class JobsOnStartup implements ApplicationRunner {

    private final JobRunner runner;
    private final DailyStatsJob dailyStats;
    private final SlaMonitorJob slaMonitor;

    public JobsOnStartup(JobRunner runner, DailyStatsJob dailyStats, SlaMonitorJob slaMonitor) {
        this.runner = runner;
        this.dailyStats = dailyStats;
        this.slaMonitor = slaMonitor;
    }

    @Override
    public void run(ApplicationArguments args) {
        runner.run(slaMonitor, JobRun.Trigger.STARTUP, null);
        runner.run(dailyStats, JobRun.Trigger.STARTUP, null);
    }
}
