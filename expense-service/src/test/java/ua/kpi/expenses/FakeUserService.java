package ua.kpi.expenses;

import io.grpc.Context;
import io.grpc.Contexts;
import io.grpc.Metadata;
import io.grpc.Server;
import io.grpc.ServerBuilder;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import io.grpc.ServerInterceptors;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import ua.kpi.grpc.auth.AuthServiceGrpc;
import ua.kpi.grpc.auth.GetUserRequest;
import ua.kpi.grpc.auth.GetUserResponse;
import ua.kpi.grpc.auth.ValidateTokenRequest;
import ua.kpi.grpc.auth.ValidateTokenResponse;

/**
 * In-process stand-in for the User Service: a real gRPC server on a random port with a tiny user registry.
 * Tokens look like {@code t-<userId>-<role>}. It mimics the real rules (GetUser needs the token in metadata,
 * is denied for auditors, and users may only look themselves up) and records the metadata it received,
 * so tests can verify that the Expense Service forwards the caller's token.
 */
public final class FakeUserService {

    /** A user known to the fake together with a token for it. */
    public record FakeUser(long id, String role, String token) {
    }

    private static final Metadata.Key<String> AUTHORIZATION =
            Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER);
    private static final Context.Key<String> AUTHORIZATION_CONTEXT = Context.key("authorization");
    private static final Pattern TOKEN = Pattern.compile("t-(\\d+)-(user|auditor|admin)");

    private static final Map<Long, String> USERS = new ConcurrentHashMap<>();
    private static final AtomicLong SEQUENCE = new AtomicLong(1000);
    private static final AtomicReference<String> LAST_GET_USER_AUTHORIZATION = new AtomicReference<>();
    private static final Server SERVER = startServer();

    private FakeUserService() {
    }

    private static Server startServer() {
        try {
            return ServerBuilder.forPort(0)
                    .addService(ServerInterceptors.intercept(new FakeAuthService(), new CaptureAuthorization()))
                    .build()
                    .start();
        } catch (IOException ex) {
            throw new IllegalStateException("Cannot start the fake User Service", ex);
        }
    }

    /**
     * Port of the fake gRPC server.
     *
     * @return listening port
     */
    public static int port() {
        return SERVER.getPort();
    }

    /**
     * Registers a new user with a unique id and returns it with a matching token.
     *
     * @param role "user", "auditor" or "admin"
     * @return the new user
     */
    public static FakeUser addUser(String role) {
        long id = SEQUENCE.incrementAndGet();
        USERS.put(id, role);
        return new FakeUser(id, role, token(id, role));
    }

    /**
     * Removes a user, so its token stops being valid.
     *
     * @param id user id
     */
    public static void removeUser(long id) {
        USERS.remove(id);
    }

    /**
     * Builds the token string for a user id and role (the user does not have to be registered).
     *
     * @param id   user id
     * @param role role name
     * @return token
     */
    public static String token(long id, String role) {
        return "t-" + id + "-" + role;
    }

    /**
     * The value of the "authorization" metadata of the most recent GetUser call (null if none).
     *
     * @return header value, for example "Bearer t-1001-user"
     */
    public static String lastGetUserAuthorization() {
        return LAST_GET_USER_AUTHORIZATION.get();
    }

    /** Captures the authorization metadata and makes it available to the service through the gRPC context. */
    private static final class CaptureAuthorization implements ServerInterceptor {
        @Override
        public <ReqT, RespT> ServerCall.Listener<ReqT> interceptCall(ServerCall<ReqT, RespT> call,
                                                                     Metadata headers,
                                                                     ServerCallHandler<ReqT, RespT> next) {
            Context context = Context.current().withValue(AUTHORIZATION_CONTEXT, headers.get(AUTHORIZATION));
            return Contexts.interceptCall(context, call, headers, next);
        }
    }

    private static final class FakeAuthService extends AuthServiceGrpc.AuthServiceImplBase {

        @Override
        public void validateToken(ValidateTokenRequest request, StreamObserver<ValidateTokenResponse> observer) {
            ValidateTokenResponse.Builder response = ValidateTokenResponse.newBuilder().setIsValid(false);
            Matcher matcher = TOKEN.matcher(request.getToken());
            if (matcher.matches() && USERS.containsKey(Long.parseLong(matcher.group(1)))) {
                response.setIsValid(true).setUserId(matcher.group(1)).addRoles(matcher.group(2));
            }
            observer.onNext(response.build());
            observer.onCompleted();
        }

        @Override
        public void getUser(GetUserRequest request, StreamObserver<GetUserResponse> observer) {
            String header = AUTHORIZATION_CONTEXT.get();
            LAST_GET_USER_AUTHORIZATION.set(header);
            if (header == null || !header.startsWith("Bearer ")) {
                observer.onError(Status.UNAUTHENTICATED.withDescription("Missing bearer token").asRuntimeException());
                return;
            }
            Matcher matcher = TOKEN.matcher(header.substring("Bearer ".length()));
            if (!matcher.matches() || !USERS.containsKey(Long.parseLong(matcher.group(1)))) {
                observer.onError(Status.UNAUTHENTICATED.withDescription("Invalid token").asRuntimeException());
                return;
            }
            long callerId = Long.parseLong(matcher.group(1));
            String role = matcher.group(2);
            boolean allowed = "admin".equals(role) || ("user".equals(role) && callerId == request.getUserId());
            if (!allowed) {
                observer.onError(Status.PERMISSION_DENIED
                        .withDescription("Access denied by gRPC RBAC Interceptor").asRuntimeException());
                return;
            }
            String targetRole = USERS.get(request.getUserId());
            GetUserResponse.Builder response = GetUserResponse.newBuilder().setExists(targetRole != null);
            if (targetRole != null) {
                response.setUserId(request.getUserId()).setName("fake-" + request.getUserId()).setRole(targetRole);
            }
            observer.onNext(response.build());
            observer.onCompleted();
        }
    }
}
