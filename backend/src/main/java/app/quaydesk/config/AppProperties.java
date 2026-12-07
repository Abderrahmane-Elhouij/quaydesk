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

    public record Demo(boolean seed) {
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
