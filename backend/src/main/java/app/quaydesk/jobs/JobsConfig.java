package app.quaydesk.jobs;

import java.util.List;

import javax.sql.DataSource;

import app.quaydesk.config.AppProperties;
import net.javacrumbs.shedlock.core.DefaultLockingTaskExecutor;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.core.LockingTaskExecutor;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;

@Configuration
@EnableScheduling
public class JobsConfig implements SchedulingConfigurer {

    private final List<BackgroundJob> jobs;
    private final JobRunner runner;
    private final AppProperties props;

    public JobsConfig(List<BackgroundJob> jobs, JobRunner runner, AppProperties props) {
        this.jobs = jobs;
        this.runner = runner;
        this.props = props;
    }

    @Override
    public void configureTasks(ScheduledTaskRegistrar registrar) {
        if (!props.jobs().schedulingEnabled()) {
            return;
        }
        for (BackgroundJob job : jobs) {
            registrar.addCronTask(() -> runner.run(job, JobRun.Trigger.SCHEDULE, null), job.cron());
        }
    }

    @Bean
    static LockProvider lockProvider(DataSource dataSource) {
        return new JdbcTemplateLockProvider(JdbcTemplateLockProvider.Configuration.builder()
                .withJdbcTemplate(new JdbcTemplate(dataSource))
                .usingDbTime()
                .build());
    }

    @Bean
    static LockingTaskExecutor lockingTaskExecutor(LockProvider lockProvider) {
        return new DefaultLockingTaskExecutor(lockProvider);
    }
}
