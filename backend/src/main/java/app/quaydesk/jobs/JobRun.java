package app.quaydesk.jobs;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "job_run")
public class JobRun {

    public enum Trigger { SCHEDULE, MANUAL, STARTUP }

    public enum Status { RUNNING, SUCCEEDED, FAILED, SKIPPED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "job_name", nullable = false)
    private String jobName;

    @Enumerated(EnumType.STRING)
    @Column(name = "trigger_type", nullable = false)
    private Trigger trigger;

    @Column(name = "triggered_by")
    private String triggeredBy;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    private int processed;

    private String message;

    protected JobRun() {
    }

    JobRun(String jobName, Trigger trigger, String triggeredBy, Instant startedAt) {
        this.jobName = jobName;
        this.trigger = trigger;
        this.triggeredBy = triggeredBy;
        this.startedAt = startedAt;
        this.status = Status.RUNNING;
    }

    void finish(Status status, int processed, String message, Instant at) {
        this.status = status;
        this.processed = processed;
        this.message = message == null ? null : message.substring(0, Math.min(message.length(), 500));
        this.finishedAt = at;
    }

    public Long getId() {
        return id;
    }

    public String getJobName() {
        return jobName;
    }

    public Trigger getTrigger() {
        return trigger;
    }

    public String getTriggeredBy() {
        return triggeredBy;
    }

    public Status getStatus() {
        return status;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getFinishedAt() {
        return finishedAt;
    }

    public int getProcessed() {
        return processed;
    }

    public String getMessage() {
        return message;
    }
}
