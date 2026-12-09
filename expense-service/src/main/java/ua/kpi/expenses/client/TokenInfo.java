package ua.kpi.expenses.client;

import java.util.List;

/**
 * Result of the gRPC ValidateToken call.
 *
 * @param valid  whether the User Service accepted the token
 * @param userId id of the token's user (null when invalid)
 * @param roles  roles of the token's user
 */
public record TokenInfo(boolean valid, Long userId, List<String> roles) {
}
