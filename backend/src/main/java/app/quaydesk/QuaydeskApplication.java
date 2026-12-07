package app.quaydesk;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class QuaydeskApplication {

    public static void main(String[] args) {
        SpringApplication.run(QuaydeskApplication.class, args);
    }
}
