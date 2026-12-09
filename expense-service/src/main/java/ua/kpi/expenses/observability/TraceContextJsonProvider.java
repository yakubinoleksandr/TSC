package ua.kpi.expenses.observability;

import ch.qos.logback.classic.spi.ILoggingEvent;
import com.fasterxml.jackson.core.JsonGenerator;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanContext;
import java.io.IOException;
import java.util.Map;
import net.logstash.logback.composite.AbstractJsonProvider;

/**
 * Adds {@code trace_id} and {@code span_id} of the current OpenTelemetry span to every JSON log line
 * (the Java counterpart of the {@code OTelTraceContextFilter} from the assignment).
 *
 * <p>The OpenTelemetry agent copies the ids into the MDC of the logging event when the event is created;
 * those values are used first because they stay correct even with asynchronous appenders. Otherwise the span
 * that is current on the logging thread is used. Outside of a trace both fields are {@code "0"}, so every
 * log line has the same shape.
 */
public class TraceContextJsonProvider extends AbstractJsonProvider<ILoggingEvent> {

    /** JSON field with the 32-hex-digit trace id. */
    public static final String TRACE_ID = "trace_id";
    /** JSON field with the 16-hex-digit span id. */
    public static final String SPAN_ID = "span_id";
    /** Value written when there is no active span. */
    public static final String NO_TRACE = "0";

    @Override
    public void writeTo(JsonGenerator generator, ILoggingEvent event) throws IOException {
        String traceId = NO_TRACE;
        String spanId = NO_TRACE;
        Map<String, String> mdc = event.getMDCPropertyMap();
        if (mdc != null && mdc.get(TRACE_ID) != null && mdc.get(SPAN_ID) != null) {
            traceId = mdc.get(TRACE_ID);
            spanId = mdc.get(SPAN_ID);
        } else {
            SpanContext context = Span.current().getSpanContext();
            if (context.isValid()) {
                traceId = context.getTraceId();
                spanId = context.getSpanId();
            }
        }
        generator.writeStringField(TRACE_ID, traceId);
        generator.writeStringField(SPAN_ID, spanId);
    }
}
