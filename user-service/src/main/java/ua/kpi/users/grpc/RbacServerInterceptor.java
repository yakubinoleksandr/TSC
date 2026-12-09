package ua.kpi.users.grpc;

import static net.logstash.logback.argument.StructuredArguments.kv;

import io.grpc.Context;
import io.grpc.Contexts;
import io.grpc.Metadata;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import io.grpc.Status;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

/**
 * Authorization at the gRPC level: reads {@code authorization: Bearer <jwt>} from the call metadata,
 * validates the token and checks the caller's role against a per-method table.
 * Methods that are not in the table (or map to an empty set) are public.
 *
 * <ul>
 *   <li>missing / invalid / expired token -> UNAUTHENTICATED</li>
 *   <li>valid token but none of the required roles -> PERMISSION_DENIED</li>
 * </ul>
 */
public class RbacServerInterceptor implements ServerInterceptor {

    /** The authenticated caller, available to service implementations through the gRPC context. */
    public static final Context.Key<GrpcPrincipal> PRINCIPAL = Context.key("principal");

    private static final Logger LOG = LoggerFactory.getLogger(RbacServerInterceptor.class);

    private static final Metadata.Key<String> AUTHORIZATION =
            Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER);
    private static final String BEARER_PREFIX = "Bearer ";

    private final Map<String, Set<String>> methodRoles;
    private final JwtDecoder decoder;

    /**
     * Creates the interceptor.
     *
     * @param methodRoles full gRPC method name (for example "auth.AuthService/GetUser") to allowed roles
     * @param decoder     verifies signature and expiry of tokens
     */
    public RbacServerInterceptor(Map<String, Set<String>> methodRoles, JwtDecoder decoder) {
        this.methodRoles = methodRoles;
        this.decoder = decoder;
    }

    @Override
    public <ReqT, RespT> ServerCall.Listener<ReqT> interceptCall(ServerCall<ReqT, RespT> call, Metadata headers,
                                                                 ServerCallHandler<ReqT, RespT> next) {
        String method = call.getMethodDescriptor().getFullMethodName();
        Set<String> required = methodRoles.getOrDefault(method, Set.of());
        if (required.isEmpty()) {
            return next.startCall(call, headers);
        }

        String header = headers.get(AUTHORIZATION);
        if (header == null || !header.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            return reject(call, Status.UNAUTHENTICATED
                    .withDescription("Missing bearer token in 'authorization' metadata"));
        }

        Jwt jwt;
        try {
            jwt = decoder.decode(header.substring(BEARER_PREFIX.length()).trim());
        } catch (JwtException ex) {
            return reject(call, Status.UNAUTHENTICATED.withDescription("Invalid or expired token"));
        }

        List<String> roles = jwt.getClaimAsStringList("roles");
        roles = roles == null ? List.of() : roles;
        if (roles.stream().noneMatch(required::contains)) {
            return reject(call, Status.PERMISSION_DENIED.withDescription("Access denied by gRPC RBAC Interceptor"));
        }

        Context context = Context.current().withValue(PRINCIPAL, new GrpcPrincipal(jwt.getSubject(), roles));
        return Contexts.interceptCall(context, call, headers, next);
    }

    private static <ReqT, RespT> ServerCall.Listener<ReqT> reject(ServerCall<ReqT, RespT> call, Status status) {
        LOG.warn("gRPC call rejected by RBAC interceptor {} {}",
                kv("grpc_method", call.getMethodDescriptor().getFullMethodName()),
                kv("grpc_status", status.getCode().name()));
        call.close(status, new Metadata());
        return new ServerCall.Listener<ReqT>() {
        };
    }
}
