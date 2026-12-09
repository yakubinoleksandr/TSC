package ua.kpi.users.auth;

import static net.logstash.logback.argument.StructuredArguments.kv;

import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.context.Scope;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.kpi.users.common.ConflictException;
import ua.kpi.users.common.UnauthorizedException;
import ua.kpi.users.observability.UserMetrics;
import ua.kpi.users.user.Role;
import ua.kpi.users.user.UserEntity;
import ua.kpi.users.user.UserRepository;
import ua.kpi.users.user.UserResponse;

/**
 * Registration and login. Both operations get their own business span (a child of the HTTP server span
 * created by the OpenTelemetry agent) and update the business metrics.
 */
@Service
public class AuthService {

    private static final Logger LOG = LoggerFactory.getLogger(AuthService.class);
    private static final AttributeKey<Long> USER_ID = AttributeKey.longKey("enduser.id");
    private static final AttributeKey<String> AUTH_RESULT = AttributeKey.stringKey("auth.result");

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final Tracer tracer;
    private final UserMetrics metrics;
    private final String dummyHash;

    /**
     * Creates the service.
     *
     * @param users           user repository
     * @param passwordEncoder Argon2 encoder
     * @param jwtService      token issuer
     * @param tracer          tracer for business spans
     * @param metrics         business metrics
     */
    public AuthService(UserRepository users, PasswordEncoder passwordEncoder, JwtService jwtService,
                       Tracer tracer, UserMetrics metrics) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.tracer = tracer;
        this.metrics = metrics;
        // Verified against when the login does not exist, so response time does not reveal valid logins.
        this.dummyHash = passwordEncoder.encode("dummy-password-for-timing");
    }

    /**
     * Registers a new user with the default role "user".
     *
     * @param request registration data
     * @return created user
     */
    @Transactional
    public UserResponse register(RegisterRequest request) {
        Span span = tracer.spanBuilder("AuthService.register").startSpan();
        try (Scope ignored = span.makeCurrent()) {
            String name = request.name().trim();
            if (users.existsByNameIgnoreCase(name)) {
                throw new ConflictException("User with name '" + name + "' already exists");
            }
            String hash = passwordEncoder.encode(request.password());
            UserResponse created;
            try {
                created = UserResponse.from(users.save(new UserEntity(name, hash, Role.USER)));
            } catch (DataIntegrityViolationException ex) {
                throw new ConflictException("User with name '" + name + "' already exists");
            }
            span.setAttribute(USER_ID, created.id());
            metrics.userRegistered();
            LOG.info("User registered {}", kv("user_id", created.id()));
            return created;
        } catch (ConflictException ex) {
            span.setStatus(StatusCode.ERROR, "user already exists");
            LOG.warn("Registration rejected: name is taken");
            throw ex;
        } finally {
            span.end();
        }
    }

    /**
     * Verifies credentials and issues an access token.
     *
     * @param request login data
     * @return access token
     */
    @Transactional(readOnly = true)
    public TokenResponse login(LoginRequest request) {
        long started = System.nanoTime();
        Span span = tracer.spanBuilder("AuthService.login").startSpan();
        try (Scope ignored = span.makeCurrent()) {
            UserEntity user = users.findByNameIgnoreCase(request.name().trim()).orElse(null);
            String hash = user != null ? user.getPasswordHash() : dummyHash;
            boolean passwordMatches = passwordEncoder.matches(request.password(), hash);
            if (user == null || !passwordMatches) {
                span.setAttribute(AUTH_RESULT, "failure");
                metrics.loginAttempt(false, Duration.ofNanos(System.nanoTime() - started));
                LOG.warn("Login failed: invalid name or password");
                throw new UnauthorizedException("Invalid name or password");
            }
            TokenResponse token = jwtService.issue(user);
            span.setAttribute(AUTH_RESULT, "success");
            span.setAttribute(USER_ID, user.getId());
            metrics.loginAttempt(true, Duration.ofNanos(System.nanoTime() - started));
            LOG.info("User logged in {} {}", kv("user_id", user.getId()), kv("role", user.getRole().value()));
            return token;
        } finally {
            span.end();
        }
    }
}
