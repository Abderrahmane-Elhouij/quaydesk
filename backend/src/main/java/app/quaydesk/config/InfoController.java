package app.quaydesk.config;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public facts the sign-in page needs before anyone is signed in. */
@RestController
@Tag(name = "Auth")
public class InfoController {

    public record Info(boolean publicDemo, boolean resetsOnRestart, boolean resetsOnSchedule) {
    }

    private final AppProperties props;

    public InfoController(AppProperties props) {
        this.props = props;
    }

    @GetMapping("/api/info")
    @Operation(summary = "Whether this instance is a shared public demo")
    public Info info() {
        var demo = props.demo();
        return new Info(demo.isPublic(), demo.resetOnStart(), !demo.resetCron().isEmpty());
    }
}
