package ua.kpi.users.grpc;

import java.util.List;

/**
 * Caller identity extracted by {@link RbacServerInterceptor} from the JWT in gRPC metadata.
 *
 * @param userId id of the caller (JWT subject)
 * @param roles  roles of the caller (JWT "roles" claim)
 */
public record GrpcPrincipal(String userId, List<String> roles) {

    public boolean hasRole(String role) {
        return roles.contains(role);
    }
}
