package ua.kpi.users.grpc;

import static net.logstash.logback.argument.StructuredArguments.kv;

import io.grpc.Status;
import io.opentelemetry.api.trace.Span;
import io.grpc.stub.StreamObserver;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;
import ua.kpi.grpc.auth.AuthServiceGrpc;
import ua.kpi.grpc.auth.GetUserRequest;
import ua.kpi.grpc.auth.GetUserResponse;
import ua.kpi.grpc.auth.ValidateTokenRequest;
import ua.kpi.grpc.auth.ValidateTokenResponse;
import ua.kpi.users.observability.UserMetrics;
import ua.kpi.users.user.Role;
import ua.kpi.users.user.UserEntity;
import ua.kpi.users.user.UserRepository;

/**
 * gRPC implementation of the AuthService contract (proto/auth.proto).
 * The server span of every call is created by the OpenTelemetry agent from the W3C {@code traceparent}
 * metadata sent by the Expense Service, so these spans join the caller's trace; here we only enrich them.
 */
@Component
public class AuthGrpcService extends AuthServiceGrpc.AuthServiceImplBase {

    private static final Logger LOG = LoggerFactory.getLogger(AuthGrpcService.class);

    private final JwtDecoder decoder;
    private final UserRepository users;
    private final UserMetrics metrics;

    /**
     * Creates the service.
     *
     * @param decoder JWT verifier
     * @param users   user repository
     * @param metrics business metrics
     */
    public AuthGrpcService(JwtDecoder decoder, UserRepository users, UserMetrics metrics) {
        this.decoder = decoder;
        this.users = users;
        this.metrics = metrics;
    }

    /**
     * Validates an access token. The token is also rejected when its user no longer exists.
     *
     * @param request          token to validate
     * @param responseObserver response stream
     */
    @Override
    public void validateToken(ValidateTokenRequest request, StreamObserver<ValidateTokenResponse> responseObserver) {
        ValidateTokenResponse.Builder response = ValidateTokenResponse.newBuilder().setIsValid(false);
        try {
            Jwt jwt = decoder.decode(request.getToken());
            long userId = Long.parseLong(jwt.getSubject());
            if (users.existsById(userId)) {
                List<String> roles = jwt.getClaimAsStringList("roles");
                response.setIsValid(true)
                        .setUserId(jwt.getSubject())
                        .addAllRoles(roles == null ? List.of() : roles);
            }
        } catch (JwtException | NumberFormatException ex) {
            response.clear().setIsValid(false);
        }
        boolean valid = response.getIsValid();
        metrics.tokenValidated(valid);
        Span.current().setAttribute("auth.token.valid", valid);
        if (valid) {
            LOG.debug("Token validated {}", kv("user_id", response.getUserId()));
        } else {
            LOG.info("Token rejected by ValidateToken");
        }
        responseObserver.onNext(response.build());
        responseObserver.onCompleted();
    }

    /**
     * Tells whether a user exists and returns the role. Regular users may only look themselves up;
     * admins may look up anybody. The caller is authenticated by {@link RbacServerInterceptor}.
     *
     * @param request          user to look up
     * @param responseObserver response stream
     */
    @Override
    public void getUser(GetUserRequest request, StreamObserver<GetUserResponse> responseObserver) {
        GrpcPrincipal caller = RbacServerInterceptor.PRINCIPAL.get();
        Span.current().setAttribute("enduser.lookup_id", request.getUserId());
        boolean self = caller != null && String.valueOf(request.getUserId()).equals(caller.userId());
        if (caller == null || (!self && !caller.hasRole(Role.ADMIN.value()))) {
            LOG.warn("GetUser denied {}", kv("lookup_id", request.getUserId()));
            responseObserver.onError(Status.PERMISSION_DENIED
                    .withDescription("Users may only look up themselves").asRuntimeException());
            return;
        }
        Optional<UserEntity> user = users.findById(request.getUserId());
        GetUserResponse.Builder response = GetUserResponse.newBuilder().setExists(user.isPresent());
        user.ifPresent(u -> response.setUserId(u.getId()).setName(u.getName()).setRole(u.getRole().value()));
        LOG.info("GetUser {} {}", kv("lookup_id", request.getUserId()), kv("exists", user.isPresent()));
        responseObserver.onNext(response.build());
        responseObserver.onCompleted();
    }
}
