package ua.kpi.expenses.health;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Pure unit tests (no Spring context, no database, no mocking framework):
 * the clock is frozen and the database is replaced by a hand-written stub.
 */
class HealthControllerUnitTest {

    private static final Clock FROZEN = Clock.fixed(Instant.parse("2026-10-05T12:00:00Z"), ZoneOffset.UTC);

    private static JdbcTemplate healthyDatabase() {
        return new JdbcTemplate() {
            @Override
            public <T> T queryForObject(String sql, Class<T> requiredType) {
                return null;
            }
        };
    }

    private static JdbcTemplate brokenDatabase() {
        return new JdbcTemplate() {
            @Override
            public <T> T queryForObject(String sql, Class<T> requiredType) {
                throw new DataAccessResourceFailureException("db down");
            }
        };
    }

    @Test
    void liveUsesTheFrozenClock() {
        HealthController controller = new HealthController(FROZEN, healthyDatabase());

        ResponseEntity<HealthResponse> response = controller.live();

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().status()).isEqualTo("alive");
        assertThat(response.getBody().timestamp()).isEqualTo("2026-10-05T12:00:00Z");
    }

    @Test
    void readyIsOkWhenDatabaseAnswers() {
        HealthController controller = new HealthController(FROZEN, healthyDatabase());

        ResponseEntity<HealthResponse> response = controller.ready();

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().database()).isEqualTo("connected");
        assertThat(response.getBody().timestamp()).isEqualTo("2026-10-05T12:00:00Z");
    }

    @Test
    void readyIsUnavailableWhenDatabaseIsDown() {
        HealthController controller = new HealthController(FROZEN, brokenDatabase());

        ResponseEntity<HealthResponse> response = controller.ready();

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getBody().status()).isEqualTo("not_ready");
        assertThat(response.getBody().database()).isEqualTo("unavailable");
    }
}
