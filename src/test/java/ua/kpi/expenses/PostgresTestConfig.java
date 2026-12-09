package ua.kpi.expenses;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Starts a throwaway PostgreSQL container for integration tests (requires a running Docker daemon).
 * When the environment variable USE_EXTERNAL_DB=true is set (as in CI with a PostgreSQL service),
 * no container is started and the datasource comes from SPRING_DATASOURCE_* variables instead.
 */
@TestConfiguration(proxyBeanMethods = false)
public class PostgresTestConfig {

    /**
     * PostgreSQL container wired into the Spring datasource automatically.
     *
     * @return container instance
     */
    @Bean
    @ServiceConnection
    @ConditionalOnProperty(name = "use.external.db", havingValue = "false", matchIfMissing = true)
    public PostgreSQLContainer<?> postgres() {
        return new PostgreSQLContainer<>(DockerImageName.parse("postgres:16-alpine"));
    }
}
