package ua.kpi.expenses.client;

import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Metadata;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.MetadataUtils;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import ua.kpi.expenses.common.ForbiddenException;
import ua.kpi.expenses.common.ServiceUnavailableException;
import ua.kpi.expenses.common.UnauthorizedException;
import ua.kpi.grpc.auth.AuthServiceGrpc;
import ua.kpi.grpc.auth.GetUserRequest;
import ua.kpi.grpc.auth.GetUserResponse;
import ua.kpi.grpc.auth.ValidateTokenRequest;
import ua.kpi.grpc.auth.ValidateTokenResponse;

/**
 * Synchronous gRPC client of the User Service. Every call has a deadline; network problems are reported
 * as {@link ServiceUnavailableException}.
 */
@Component
public class UserServiceClient implements DisposableBean {

    private static final Metadata.Key<String> AUTHORIZATION =
            Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER);

    private final ManagedChannel channel;
    private final AuthServiceGrpc.AuthServiceBlockingStub stub;
    private final long timeoutMs;

    /**
     * Creates the client; the connection is opened lazily on the first call.
     *
     * @param host      User Service gRPC host
     * @param port      User Service gRPC port
     * @param timeoutMs deadline of every call in milliseconds
     */
    public UserServiceClient(@Value("${app.user-service.grpc.host:localhost}") String host,
                             @Value("${app.user-service.grpc.port:9090}") int port,
                             @Value("${app.user-service.grpc.timeout-ms:3000}") long timeoutMs) {
        this.channel = ManagedChannelBuilder.forAddress(host, port).usePlaintext().build();
        this.stub = AuthServiceGrpc.newBlockingStub(channel);
        this.timeoutMs = timeoutMs;
    }

    /**
     * Asks the User Service whether a token is valid.
     *
     * @param token access token (the value after "Bearer ")
     * @return validation result
     */
    public TokenInfo validateToken(String token) {
        try {
            ValidateTokenResponse response = stub.withDeadlineAfter(timeoutMs, TimeUnit.MILLISECONDS)
                    .validateToken(ValidateTokenRequest.newBuilder().setToken(token).build());
            if (!response.getIsValid()) {
                return new TokenInfo(false, null, List.of());
            }
            return new TokenInfo(true, Long.valueOf(response.getUserId()), response.getRolesList());
        } catch (StatusRuntimeException ex) {
            throw translate(ex);
        } catch (NumberFormatException ex) {
            return new TokenInfo(false, null, List.of());
        }
    }

    /**
     * Checks that a user exists and returns its role. The caller's token travels in gRPC metadata.
     *
     * @param userId user to look up
     * @param token  the caller's access token
     * @return the user, or empty if it does not exist
     */
    public Optional<RemoteUser> getUser(long userId, String token) {
        Metadata metadata = new Metadata();
        metadata.put(AUTHORIZATION, "Bearer " + token);
        try {
            GetUserResponse response = stub.withDeadlineAfter(timeoutMs, TimeUnit.MILLISECONDS)
                    .withInterceptors(MetadataUtils.newAttachHeadersInterceptor(metadata))
                    .getUser(GetUserRequest.newBuilder().setUserId(userId).build());
            if (!response.getExists()) {
                return Optional.empty();
            }
            return Optional.of(new RemoteUser(response.getUserId(), response.getName(), response.getRole()));
        } catch (StatusRuntimeException ex) {
            throw translate(ex);
        }
    }

    private static RuntimeException translate(StatusRuntimeException ex) {
        String description = ex.getStatus().getDescription();
        return switch (ex.getStatus().getCode()) {
            case UNAUTHENTICATED -> new UnauthorizedException(description);
            case PERMISSION_DENIED -> new ForbiddenException(description);
            default -> new ServiceUnavailableException("User service is unavailable");
        };
    }

    @Override
    public void destroy() throws InterruptedException {
        channel.shutdown();
        if (!channel.awaitTermination(3, TimeUnit.SECONDS)) {
            channel.shutdownNow();
        }
    }
}
