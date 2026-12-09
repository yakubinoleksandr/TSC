package ua.kpi.expenses.observability;

import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.api.metrics.DoubleHistogram;
import io.opentelemetry.api.metrics.LongCounter;
import io.opentelemetry.api.metrics.Meter;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Business metrics of the Expense Service (OpenTelemetry Counter and Histogram).
 * They reach Prometheus through the OTel Collector; dots become underscores there:
 *
 * <ul>
 *   <li>{@code expense.records.created{category_scope}} -> {@code expense_records_created_total}</li>
 *   <li>{@code expense.record.amount{category_scope}} -> {@code expense_record_amount_bucket|_sum|_count}</li>
 *   <li>{@code expense.records.deleted} -> {@code expense_records_deleted_total}</li>
 *   <li>{@code expense.categories.created{category_scope}} -> {@code expense_categories_created_total}</li>
 * </ul>
 */
@Component
public class ExpenseMetrics {

    static final AttributeKey<String> CATEGORY_SCOPE = AttributeKey.stringKey("category_scope");

    /** Bucket boundaries of the amount histogram (UAH). */
    static final List<Double> AMOUNT_BUCKETS =
            List.of(10.0, 50.0, 100.0, 250.0, 500.0, 1000.0, 2500.0, 5000.0, 10000.0, 50000.0);

    private static final Attributes GLOBAL = Attributes.of(CATEGORY_SCOPE, "global");
    private static final Attributes PERSONAL = Attributes.of(CATEGORY_SCOPE, "personal");

    private final LongCounter recordsCreated;
    private final DoubleHistogram recordAmount;
    private final LongCounter recordsDeleted;
    private final LongCounter categoriesCreated;

    /**
     * Creates the instruments.
     *
     * @param openTelemetry OpenTelemetry API entry point
     */
    public ExpenseMetrics(OpenTelemetry openTelemetry) {
        Meter meter = openTelemetry.getMeter(TelemetryConfig.INSTRUMENTATION_SCOPE);
        this.recordsCreated = meter.counterBuilder("expense.records.created")
                .setDescription("Number of created expense records")
                .setUnit("{record}")
                .build();
        // "{UAH}" is an annotation, so the Prometheus name gets no unit suffix: expense_record_amount_*
        this.recordAmount = meter.histogramBuilder("expense.record.amount")
                .setDescription("Distribution of expense amounts")
                .setUnit("{UAH}")
                .setExplicitBucketBoundariesAdvice(AMOUNT_BUCKETS)
                .build();
        this.recordsDeleted = meter.counterBuilder("expense.records.deleted")
                .setDescription("Number of deleted expense records")
                .setUnit("{record}")
                .build();
        this.categoriesCreated = meter.counterBuilder("expense.categories.created")
                .setDescription("Number of created categories by scope (global / personal)")
                .setUnit("{category}")
                .build();
    }

    /**
     * Counts a created record and records its amount.
     *
     * @param amount         spent amount
     * @param globalCategory whether the record belongs to a global category
     */
    public void recordCreated(BigDecimal amount, boolean globalCategory) {
        Attributes attributes = scope(globalCategory);
        recordsCreated.add(1, attributes);
        recordAmount.record(amount.doubleValue(), attributes);
    }

    /** Counts a deleted record. */
    public void recordDeleted() {
        recordsDeleted.add(1);
    }

    /**
     * Counts a created category.
     *
     * @param global whether the category is global
     */
    public void categoryCreated(boolean global) {
        categoriesCreated.add(1, scope(global));
    }

    private static Attributes scope(boolean global) {
        return global ? GLOBAL : PERSONAL;
    }
}
