package app.quaydesk.jobs;

/** A unit of background work that can run on a schedule or be started by a lead from the Jobs page. */
public interface BackgroundJob {

    /** Stable id, also used as the lock name. */
    String name();

    String title();

    String description();

    /** Spring cron expression (six fields, seconds first). */
    String cron();

    JobOutcome execute();

    record JobOutcome(int processed, String message) {
    }
}
