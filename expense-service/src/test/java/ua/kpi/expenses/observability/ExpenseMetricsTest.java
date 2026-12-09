package ua.kpi.expenses.observability;

import static org.assertj.core.api.Assertions.assertThat;

import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.sdk.OpenTelemetrySdk;
import io.opentelemetry.sdk.metrics.SdkMeterProvider;
import io.opentelemetry.sdk.metrics.data.HistogramPointData;
import io.opentelemetry.sdk.metrics.data.LongPointData;
import io.opentelemetry.sdk.metrics.data.MetricData;
import io.opentelemetry.sdk.testing.exporter.InMemoryMetricReader;
import java.math.BigDecimal;
import java.util.Collection;
import org.assertj.core.data.Offset;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * Business metrics are real OpenTelemetry Counters / Histograms with the expected names and attributes.
 */
class ExpenseMetricsTest {

    private static final Attributes GLOBAL = Attributes.of(ExpenseMetrics.CATEGORY_SCOPE, "global");
    private static final Attributes PERSONAL = Attributes.of(ExpenseMetrics.CATEGORY_SCOPE, "personal");

    private final InMemoryMetricReader reader = InMemoryMetricReader.create();
    private final SdkMeterProvider meterProvider = SdkMeterProvider.builder().registerMetricReader(reader).build();
    private final ExpenseMetrics metrics =
            new ExpenseMetrics(OpenTelemetrySdk.builder().setMeterProvider(meterProvider).build());

    @AfterEach
    void tearDown() {
        meterProvider.close();
    }

    @Test
    void countsCreatedRecordsAndRecordsTheirAmounts() {
        metrics.recordCreated(new BigDecimal("100.50"), true);
        metrics.recordCreated(new BigDecimal("20.00"), true);
        metrics.recordCreated(new BigDecimal("7.25"), false);

        Collection<MetricData> data = reader.collectAllMetrics();
        assertThat(counter(data, "expense.records.created", GLOBAL)).isEqualTo(2);
        assertThat(counter(data, "expense.records.created", PERSONAL)).isEqualTo(1);

        HistogramPointData global = metric(data, "expense.record.amount").getHistogramData().getPoints().stream()
                .filter(p -> p.getAttributes().equals(GLOBAL))
                .findFirst().orElseThrow();
        assertThat(global.getCount()).isEqualTo(2);
        assertThat(global.getSum()).isCloseTo(120.5, Offset.offset(1e-9));
        assertThat(global.getBoundaries()).containsExactlyElementsOf(ExpenseMetrics.AMOUNT_BUCKETS);
    }

    @Test
    void countsDeletedRecordsAndCreatedCategories() {
        metrics.recordDeleted();
        metrics.categoryCreated(true);
        metrics.categoryCreated(false);
        metrics.categoryCreated(false);

        Collection<MetricData> data = reader.collectAllMetrics();
        assertThat(counter(data, "expense.records.deleted", Attributes.empty())).isEqualTo(1);
        assertThat(counter(data, "expense.categories.created", GLOBAL)).isEqualTo(1);
        assertThat(counter(data, "expense.categories.created", PERSONAL)).isEqualTo(2);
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
