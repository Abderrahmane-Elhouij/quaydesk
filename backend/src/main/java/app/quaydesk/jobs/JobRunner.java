package app.quaydesk.jobs;

import java.time.Clock;
import java.time.Duration;

import app.quaydesk.jobs.BackgroundJob.JobOutcome;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockingTaskExecutor;
import net.javacrumbs.shedlock.core.LockingTaskExecutor.TaskResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Runs a job under a ShedLock lock and records the outcome in {@code job_run}.
 * Scheduled and manual runs go through the same path, so two instances of the API
 * (or a lead clicking "Run now" during a scheduled run) never process the same data twice.
 */
@Component
public class JobRunner {

    private static final Logger log = LoggerFactory.getLogger(JobRunner.class);
    private static final Duration LOCK_AT_MOST = Duration.ofMinutes(15);

    private final LockingTaskExecutor locks;
    private final JobRunRepository runs;
    private final Clock clock;

    public JobRunner(LockingTaskExecutor locks, JobRunRepository runs, Clock clock) {
        this.locks = locks;
        this.runs = runs;
        this.clock = clock;
    }

    public JobRun run(BackgroundJob job, JobRun.Trigger trigger, String triggeredBy) {
        JobRun run = runs.save(new JobRun(job.name(), trigger, triggeredBy, clock.instant()));
        try {
            TaskResult<JobOutcome> result = locks.executeWithLock(job::execute,
                    new LockConfiguration(clock.instant(), job.name(), LOCK_AT_MOST, Duration.ZERO));
            if (result.wasExecuted()) {
                JobOutcome outcome = result.getResult();
                run.finish(JobRun.Status.SUCCEEDED, outcome.processed(), outcome.message(), clock.instant());
                log.info("Job {} finished: {}", job.name(), outcome.message());
            } else {
                run.finish(JobRun.Status.SKIPPED, 0, "Skipped: another run held the lock", clock.instant());
            }
        } catch (Throwable e) {
            log.error("Job {} failed", job.name(), e);
            run.finish(JobRun.Status.FAILED, 0, e.getClass().getSimpleName() + ": " + e.getMessage(), clock.instant());
        }
        return runs.save(run);
    }
}
