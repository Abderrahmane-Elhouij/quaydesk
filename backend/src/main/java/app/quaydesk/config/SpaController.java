package app.quaydesk.config;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * In the single-container build the Angular app is bundled into the jar (classpath:/static).
 * Deep links such as /tickets/42 have to return index.html so the Angular router can take over.
 * In the three-container setup there is no index.html in the jar and these paths simply 404.
 */
@Controller
public class SpaController {

    @GetMapping({"/login", "/overview", "/tickets", "/tickets/{id}", "/import", "/jobs", "/team"})
    public String app() {
        return "forward:/index.html";
    }
}
