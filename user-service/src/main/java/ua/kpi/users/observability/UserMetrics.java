package ua.kpi.users.observability;

import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.api.metrics.DoubleHistogram;
import io.opentelemetry.api.metrics.LongCounter;
import io.opentelemetry.api.metrics.Meter;
import java.time.Duration;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Business metrics of the User Service (OpenTelemetry Counter and Histogram).
 * They reach Prometheus through the OTel Collector; dots become underscores there:
 *
 * <ul>
 *   <li>{@code users.registrations} -> {@code users_registrations_total}</li>
 *   <li>{@code users.logins{result}} -> {@code users_logins_total}</li>
 *   <li>{@code users.login.duration{result}} -> {@code users_login_duration_seconds_bucket|_sum|_count}</li>
 *   <li>{@code users.token.validations{valid}} -> {@code users_token_validations_total}</li>
 * </ul>
 */
@Component
public class UserMetrics {

    static final AttributeKey<String> RESULT = AttributeKey.stringKey("result");
    static final AttributeKey<String> VALID = AttributeKey.stringKey("valid");

    /** Argon2id makes a login take tens to hundreds of milliseconds, hence these buckets (seconds). */
    static final List<Double> LOGIN_DURATION_BUCKETS = List.of(0.025, 0.05, 0.1, 0.25, 0.5, 1.0, 2.5, 5.0);

    private static final Attributes SUCCESS = Attributes.of(RESULT, "success");
    private static final Attributes FAILURE = Attributes.of(RESULT, "failure");
    private static final Attributes VALID_TOKEN = Attributes.of(VALID, "true");
    private static final Attributes INVALID_TOKEN = Attributes.of(VALID, "false");

    private final LongCounter registrations;
    private final LongCounter logins;
    private final DoubleHistogram loginDuration;
    private final LongCounter tokenValidations;

    /**
     * Creates the instruments.
     *
     * @param openTelemetry OpenTelemetry API entry point
     */
    public UserMetrics(OpenTelemetry openTelemetry) {
        Meter meter = openTelemetry.getMeter(TelemetryConfig.INSTRUMENTATION_SCOPE);
        this.registrations = meter.counterBuilder("users.registrations")
                .setDescription("Number of successfully registered users")
                .setUnit("{user}")
                .build();
        this.logins = meter.counterBuilder("users.logins")
                .setDescription("Number of login attempts by result (success / failure)")
                .setUnit("{login}")
                .build();
        this.loginDuration = meter.histogramBuilder("users.login.duration")
                .setDescription("Duration of a login (password hashing included)")
                .setUnit("s")
                .setExplicitBucketBoundariesAdvice(LOGIN_DURATION_BUCKETS)
                .build();
        this.tokenValidations = meter.counterBuilder("users.token.validations")
                .setDescription("Number of gRPC ValidateToken calls by result")
                .setUnit("{validation}")
                .build();
    }

    /** Counts a successful registration. */
    public void userRegistered() {
        registrations.add(1);
    }

    /**
     * Counts a login attempt and records its duration.
     *
     * @param success  whether the credentials were accepted
     * @param duration how long the login took
     */
    public void loginAttempt(boolean success, Duration duration) {
        Attributes attributes = success ? SUCCESS : FAILURE;
        logins.add(1, attributes);
        loginDuration.record(duration.toNanos() / 1_000_000_000.0, attributes);
    }

    /**
     * Counts a token validation.
     *
     * @param valid whether the token was accepted
     */
    public void tokenValidated(boolean valid) {
        tokenValidations.add(1, valid ? VALID_TOKEN : INVALID_TOKEN);
    }
}
