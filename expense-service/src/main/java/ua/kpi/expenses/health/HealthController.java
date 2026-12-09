package ua.kpi.expenses.health;

import java.time.Clock;
import java.time.Instant;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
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
    private final JdbcTemplate jdbc;

    /**
     * Creates the controller.
     *
     * @param clock UTC clock used to build timestamps
     * @param jdbc  JDBC access used to probe the database
     */
    public HealthController(Clock clock, JdbcTemplate jdbc) {
        this.clock = clock;
        this.jdbc = jdbc;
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
     * Readiness probe: confirms that the service can handle traffic, i.e. the database responds.
     *
     * @return 200 OK with status "ready" and database "connected", or 503 when the database is down
     */
    @GetMapping("/ready")
    public ResponseEntity<HealthResponse> ready() {
        try {
            jdbc.queryForObject("SELECT 1", Integer.class);
        } catch (DataAccessException ex) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(new HealthResponse("not_ready", "unavailable", now()));
        }
        return ResponseEntity.ok(new HealthResponse("ready", "connected", now()));
    }

    private String now() {
        return Instant.now(clock).toString();
    }
}
