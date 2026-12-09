package ua.kpi.expenses.observability;

import io.opentelemetry.api.GlobalOpenTelemetry;
import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.api.trace.Tracer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenTelemetry entry point of the Expense Service.
 *
 * <p>The SDK (TracerProvider with a BatchSpanProcessor and an OTLP span exporter, MeterProvider with a
 * PeriodicExportingMetricReader and an OTLP metric exporter, the W3C Trace Context propagator and the
 * {@code service.name} resource) is created by the OpenTelemetry Java agent from the {@code OTEL_*} environment
 * variables (see docker-compose.yaml). The agent also instruments Spring MVC, the gRPC client and JDBC; outgoing
 * gRPC calls carry the W3C {@code traceparent} in their metadata, so the User Service joins the same trace.
 *
 * <p>The application code only talks to the OpenTelemetry API: business spans and business metrics.
 * Without the agent (unit and integration tests, {@code mvn spring-boot:run}) {@link GlobalOpenTelemetry}
 * is a no-op implementation, so nothing is exported and nothing breaks.
 */
@Configuration
public class TelemetryConfig {

    /** Instrumentation scope of the hand-written spans and metrics. */
    public static final String INSTRUMENTATION_SCOPE = "ua.kpi.expenses";

    /**
     * The OpenTelemetry instance configured by the Java agent (or a no-op one).
     *
     * @return OpenTelemetry API entry point
     */
    @Bean
    public OpenTelemetry openTelemetry() {
        return GlobalOpenTelemetry.get();
    }

    /**
     * Tracer for business spans.
     *
     * @param openTelemetry OpenTelemetry API entry point
     * @return tracer of this service
     */
    @Bean
    public Tracer tracer(OpenTelemetry openTelemetry) {
        return openTelemetry.getTracer(INSTRUMENTATION_SCOPE);
    }
}
