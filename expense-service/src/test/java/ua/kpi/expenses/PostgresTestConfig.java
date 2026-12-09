package ua.kpi.expenses;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Starts a throwaway PostgreSQL container for integration tests (requires a running Docker daemon).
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
    public PostgreSQLContainer<?> postgres() {
        return new PostgreSQLContainer<>(DockerImageName.parse("postgres:16-alpine"));
    }
}
