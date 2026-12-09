package ua.kpi.users.observability;

import static org.assertj.core.api.Assertions.assertThat;

import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.sdk.OpenTelemetrySdk;
import io.opentelemetry.sdk.metrics.SdkMeterProvider;
import io.opentelemetry.sdk.metrics.data.HistogramPointData;
import io.opentelemetry.sdk.metrics.data.LongPointData;
import io.opentelemetry.sdk.metrics.data.MetricData;
import io.opentelemetry.sdk.testing.exporter.InMemoryMetricReader;
import java.time.Duration;
import java.util.Collection;
import org.assertj.core.data.Offset;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * Business metrics are real OpenTelemetry Counters / Histograms with the expected names and attributes.
 */
class UserMetricsTest {

    private final InMemoryMetricReader reader = InMemoryMetricReader.create();
    private final SdkMeterProvider meterProvider = SdkMeterProvider.builder().registerMetricReader(reader).build();
    private final UserMetrics metrics =
            new UserMetrics(OpenTelemetrySdk.builder().setMeterProvider(meterProvider).build());

    @AfterEach
    void tearDown() {
        meterProvider.close();
    }

    @Test
    void countsRegistrations() {
        metrics.userRegistered();
        metrics.userRegistered();

        assertThat(counter(reader.collectAllMetrics(), "users.registrations", Attributes.empty())).isEqualTo(2);
    }

    @Test
    void countsLoginsByResultAndRecordsTheirDuration() {
        metrics.loginAttempt(true, Duration.ofMillis(120));
        metrics.loginAttempt(true, Duration.ofMillis(80));
        metrics.loginAttempt(false, Duration.ofMillis(100));

        Collection<MetricData> data = reader.collectAllMetrics();
        Attributes success = Attributes.of(UserMetrics.RESULT, "success");
        Attributes failure = Attributes.of(UserMetrics.RESULT, "failure");
        assertThat(counter(data, "users.logins", success)).isEqualTo(2);
        assertThat(counter(data, "users.logins", failure)).isEqualTo(1);

        MetricData duration = metric(data, "users.login.duration");
        assertThat(duration.getUnit()).isEqualTo("s");
        HistogramPointData point = duration.getHistogramData().getPoints().stream()
                .filter(p -> p.getAttributes().equals(success))
                .findFirst().orElseThrow();
        assertThat(point.getCount()).isEqualTo(2);
        assertThat(point.getSum()).isCloseTo(0.2, Offset.offset(1e-9));
        assertThat(point.getBoundaries()).containsExactlyElementsOf(UserMetrics.LOGIN_DURATION_BUCKETS);
    }

    @Test
    void countsTokenValidationsByResult() {
        metrics.tokenValidated(true);
        metrics.tokenValidated(false);
        metrics.tokenValidated(false);

        Collection<MetricData> data = reader.collectAllMetrics();
        assertThat(counter(data, "users.token.validations", Attributes.of(UserMetrics.VALID, "true"))).isEqualTo(1);
        assertThat(counter(data, "users.token.validations", Attributes.of(UserMetrics.VALID, "false"))).isEqualTo(2);
    }

    private static MetricData metric(Collection<MetricData> data, String name) {
        return data.stream().filter(m -> m.getName().equals(name)).findFirst().orElseThrow();
    }

    private static long counter(Collection<MetricData> data, String name, Attributes attributes) {
        return metric(data, name).getLongSumData().getPoints().stream()
                .filter(p -> p.getAttributes().equals(attributes))
                .mapToLong(LongPointData::getValue)
                .sum();
    }
}
