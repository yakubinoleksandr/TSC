package ua.kpi.expenses.observability;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.spi.LoggingEvent;
import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.context.Scope;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import java.io.IOException;
import java.io.StringWriter;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * The JSON log line carries the ids of the current OpenTelemetry span.
 */
class TraceContextJsonProviderTest {

    private final TraceContextJsonProvider provider = new TraceContextJsonProvider();

    @Test
    void writesIdsOfTheCurrentSpan() throws IOException {
        try (SdkTracerProvider tracerProvider = SdkTracerProvider.builder().build()) {
            Span span = tracerProvider.get("test").spanBuilder("operation").startSpan();
            try (Scope ignored = span.makeCurrent()) {
                JsonNode json = render(event(Map.of()));
                assertThat(json.get("trace_id").asText()).isEqualTo(span.getSpanContext().getTraceId()).hasSize(32);
                assertThat(json.get("span_id").asText()).isEqualTo(span.getSpanContext().getSpanId()).hasSize(16);
            } finally {
                span.end();
            }
        }
    }

    @Test
    void writesZerosOutsideOfATrace() throws IOException {
        JsonNode json = render(event(Map.of()));
        assertThat(json.get("trace_id").asText()).isEqualTo("0");
        assertThat(json.get("span_id").asText()).isEqualTo("0");
    }

    @Test
    void prefersIdsCapturedInTheEventMdc() throws IOException {
        String traceId = "4bf92f3577b34da6a3ce929d0e0e4736";
        String spanId = "00f067aa0ba902b7";
        JsonNode json = render(event(Map.of("trace_id", traceId, "span_id", spanId)));
        assertThat(json.get("trace_id").asText()).isEqualTo(traceId);
        assertThat(json.get("span_id").asText()).isEqualTo(spanId);
    }

    private static LoggingEvent event(Map<String, String> mdc) {
        LoggingEvent event = new LoggingEvent();
        event.setMDCPropertyMap(mdc);
        return event;
    }

    private JsonNode render(LoggingEvent event) throws IOException {
        StringWriter out = new StringWriter();
        try (JsonGenerator generator = new JsonFactory().createGenerator(out)) {
            generator.writeStartObject();
            provider.writeTo(generator, event);
            generator.writeEndObject();
        }
        return new ObjectMapper().readTree(out.toString());
    }
}
