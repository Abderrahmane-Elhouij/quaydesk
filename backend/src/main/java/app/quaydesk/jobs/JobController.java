package app.quaydesk.jobs;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import app.quaydesk.common.NotFoundException;
import app.quaydesk.common.PageResponse;
import app.quaydesk.config.AppProperties;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/jobs")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Jobs")
public class JobController {

    public record JobView(String name, String title, String description, String cron, Instant nextRunAt,
            RunView lastRun) {
    }

    public record RunView(Long id, String job, JobRun.Trigger trigger, String triggeredBy, JobRun.Status status,
            Instant startedAt, Instant finishedAt, Long durationMs, int processed, String message) {

        static RunView of(JobRun r) {
            Long duration = r.getFinishedAt() == null ? null
                    : Duration.between(r.getStartedAt(), r.getFinishedAt()).toMillis();
            return new RunView(r.getId(), r.getJobName(), r.getTrigger(), r.getTriggeredBy(), r.getStatus(),
                    r.getStartedAt(), r.getFinishedAt(), duration, r.getProcessed(), r.getMessage());
        }
    }

    private final List<BackgroundJob> jobs;
    private final JobRunner runner;
    private final JobRunRepository runs;
    private final AppProperties props;
    private final Clock clock;

    public JobController(List<BackgroundJob> jobs, JobRunner runner, JobRunRepository runs, AppProperties props,
            Clock clock) {
        this.jobs = jobs;
        this.runner = runner;
        this.runs = runs;
        this.props = props;
        this.clock = clock;
    }

    @GetMapping
    @Operation(summary = "Registered jobs with their schedule and last run")
    public List<JobView> list() {
        return jobs.stream()
                .map(job -> new JobView(job.name(), job.title(), job.description(), job.cron(), nextRun(job),
                        runs.findFirstByJobNameOrderByStartedAtDesc(job.name()).map(RunView::of).orElse(null)))
                .toList();
    }

    @GetMapping("/runs")
    @Operation(summary = "Run history, newest first")
    public PageResponse<RunView> history(@RequestParam(required = false) String job,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        var pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        var result = job == null || job.isBlank()
                ? runs.findAllByOrderByStartedAtDesc(pageable)
                : runs.findByJobNameOrderByStartedAtDesc(job, pageable);
        return PageResponse.of(result, RunView::of);
    }

    @PostMapping("/{name}/run")
    @Operation(summary = "Run a job now (waits for it to finish)")
    public RunView runNow(@PathVariable String name, @AuthenticationPrincipal Jwt jwt) {
        BackgroundJob job = jobs.stream().filter(j -> j.name().equals(name)).findFirst()
                .orElseThrow(() -> new NotFoundException("Job", name));
        return RunView.of(runner.run(job, JobRun.Trigger.MANUAL, jwt.getClaimAsString("name")));
    }

    private Instant nextRun(BackgroundJob job) {
        if (!props.jobs().schedulingEnabled()) {
            return null;
        }
        var next = CronExpression.parse(job.cron()).next(clock.instant().atZone(ZoneOffset.UTC));
        return next == null ? null : next.toInstant();
    }
}
