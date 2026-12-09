package ua.kpi.expenses;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Provides a UTC clock bean (replaceable in tests).
 */
@Configuration
public class ClockConfig {

    /**
     * Returns the system clock in UTC.
     *
     * @return UTC clock
     */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
