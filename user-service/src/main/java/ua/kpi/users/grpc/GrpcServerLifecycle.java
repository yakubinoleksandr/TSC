package ua.kpi.users.grpc;

import io.grpc.Server;
import io.grpc.ServerBuilder;
import io.grpc.ServerInterceptors;
import io.grpc.protobuf.services.ProtoReflectionService;
import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.SmartLifecycle;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.stereotype.Component;

/**
 * Starts and stops the gRPC server together with the Spring application context.
 * The AuthService is protected by {@link RbacServerInterceptor}; server reflection is enabled for tooling.
 */
@Component
public class GrpcServerLifecycle implements SmartLifecycle {

    private static final Logger LOG = LoggerFactory.getLogger(GrpcServerLifecycle.class);

    /** Roles allowed per gRPC method. ValidateToken is public: the token is part of the request. */
    static final Map<String, Set<String>> METHOD_ROLES = Map.of(
            "auth.AuthService/GetUser", Set.of("user", "admin"));

    private final int port;
    private final AuthGrpcService authService;
    private final JwtDecoder decoder;
    private Server server;

    /**
     * Creates the lifecycle bean.
     *
     * @param port        port to listen on (0 picks a free port)
     * @param authService AuthService implementation
     * @param decoder     JWT verifier used by the interceptor
     */
    public GrpcServerLifecycle(@Value("${app.grpc.port:9090}") int port, AuthGrpcService authService,
                               JwtDecoder decoder) {
        this.port = port;
        this.authService = authService;
        this.decoder = decoder;
    }

    @Override
    public synchronized void start() {
        try {
            RbacServerInterceptor interceptor = new RbacServerInterceptor(METHOD_ROLES, decoder);
            server = ServerBuilder.forPort(port)
                    .addService(ServerInterceptors.intercept(authService, interceptor))
                    .addService(ProtoReflectionService.newInstance())
                    .build()
                    .start();
            LOG.info("gRPC server started on port {}", server.getPort());
        } catch (IOException ex) {
            throw new IllegalStateException("Cannot start gRPC server on port " + port, ex);
        }
    }

    @Override
    public synchronized void stop() {
        if (server == null) {
            return;
        }
        server.shutdown();
        try {
            if (!server.awaitTermination(5, TimeUnit.SECONDS)) {
                server.shutdownNow();
            }
        } catch (InterruptedException ex) {
            server.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public synchronized boolean isRunning() {
        return server != null && !server.isShutdown();
    }

    /**
     * Returns the port the server really listens on (useful when configured with 0).
     *
     * @return bound port
     */
    public synchronized int getPort() {
        return server.getPort();
    }
}
