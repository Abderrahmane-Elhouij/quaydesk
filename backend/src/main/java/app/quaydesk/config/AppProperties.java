package app.quaydesk.config;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(Jwt jwt, Cors cors, Demo demo, Jobs jobs) {

    public record Jwt(String secret, Duration ttl) {
    }

    public record Cors(List<String> allowedOrigins) {
    }

    /**
     * @param seed              fill an empty database with demo data
     * @param resetOnStart      at start-up, regenerate the demo data once it is older than {@code keepFor}
     * @param keepFor           how long generated demo data is reused across restarts
     * @param resetCron         when set, a "Demo reset" job regenerates the data on this schedule
     * @param protectedAccounts sign-ins that visitors of a public demo must not be able to break
     */
    public record Demo(boolean seed, boolean resetOnStart, Duration keepFor, String resetCron,
            List<String> protectedAccounts) {

        public Demo {
            keepFor = keepFor == null ? Duration.ofHours(12) : keepFor;
            resetCron = resetCron == null ? "" : resetCron.trim();
            protectedAccounts = protectedAccounts == null ? List.of()
                    : protectedAccounts.stream().map(String::trim).filter(s -> !s.isEmpty()).map(String::toLowerCase).toList();
        }

        public boolean isPublic() {
            return resetOnStart || !resetCron.isEmpty();
        }

        public boolean isProtected(String email) {
            return email != null && protectedAccounts.contains(email.trim().toLowerCase());
        }
    }

    public record Jobs(
            boolean schedulingEnabled,
            String slaMonitorCron,
            String dailyStatsCron,
            String autoCloseCron,
            Duration autoCloseAfter) {

        public Jobs {
            if (autoCloseAfter == null) {
                autoCloseAfter = Duration.ofDays(7);
            }
        }
    }
}
