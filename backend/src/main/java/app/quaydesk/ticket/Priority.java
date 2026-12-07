package app.quaydesk.ticket;

import java.time.Duration;
import java.util.Arrays;

/** Priority drives the resolution target (SLA). Stored as its level so it sorts naturally. */
public enum Priority {
    LOW(1, "Low", Duration.ofHours(120)),
    MEDIUM(2, "Medium", Duration.ofHours(72)),
    HIGH(3, "High", Duration.ofHours(24)),
    URGENT(4, "Urgent", Duration.ofHours(4));

    private final int level;
    private final String label;
    private final Duration resolutionTarget;

    Priority(int level, String label, Duration resolutionTarget) {
        this.level = level;
        this.label = label;
        this.resolutionTarget = resolutionTarget;
    }

    public int level() {
        return level;
    }

    public String label() {
        return label;
    }

    public Duration resolutionTarget() {
        return resolutionTarget;
    }

    public static Priority ofLevel(int level) {
        return Arrays.stream(values()).filter(p -> p.level == level).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown priority level " + level));
    }
}
