package ua.kpi.expenses.health;

import java.time.Clock;
import java.time.Instant;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * System endpoints used by orchestrators to probe the service state.
 */
@RestController
@RequestMapping("/healthz")
public class HealthController {

    private final Clock clock;

    /**
     * Creates the controller.
     *
     * @param clock UTC clock used to build timestamps
     */
    public HealthController(Clock clock) {
        this.clock = clock;
    }

    /**
     * Liveness probe: confirms that the application process is running.
     *
     * @return 200 OK with status "alive" and a UTC timestamp
     */
    @GetMapping("/live")
    public ResponseEntity<HealthResponse> live() {
        return ResponseEntity.ok(new HealthResponse("alive", null, now()));
    }

    /**
     * Readiness probe: confirms that the service can handle traffic.
     * No external dependencies are connected yet in Lab 1.
     *
     * @return 200 OK with status "ready", dependency state and a UTC timestamp
     */
    @GetMapping("/ready")
    public ResponseEntity<HealthResponse> ready() {
        return ResponseEntity.ok(new HealthResponse("ready", "not_connected_yet", now()));
    }

    private String now() {
        return Instant.now(clock).toString();
    }
}
