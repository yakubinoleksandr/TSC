package ua.kpi.expenses.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.ServerSocket;
import org.junit.jupiter.api.Test;
import ua.kpi.expenses.FakeUserService;
import ua.kpi.expenses.FakeUserService.FakeUser;
import ua.kpi.expenses.client.TokenInfo;
import ua.kpi.expenses.client.UserServiceClient;
import ua.kpi.expenses.common.ForbiddenException;
import ua.kpi.expenses.common.ServiceUnavailableException;
import ua.kpi.expenses.common.UnauthorizedException;

/**
 * Unit tests of the gRPC client: result mapping and translation of gRPC errors (no Spring context).
 */
class UserServiceClientTest {

    private final UserServiceClient client = new UserServiceClient("localhost", FakeUserService.port(), 2000);

    @Test
    void validateTokenReportsValidityUserAndRoles() {
        FakeUser user = FakeUserService.addUser("user");

        TokenInfo valid = client.validateToken(user.token());
        TokenInfo invalid = client.validateToken("nope");

        assertThat(valid.valid()).isTrue();
        assertThat(valid.userId()).isEqualTo(user.id());
        assertThat(valid.roles()).containsExactly("user");
        assertThat(invalid.valid()).isFalse();
        assertThat(invalid.roles()).isEmpty();
    }

    @Test
    void getUserSendsTheTokenInMetadataAndReturnsTheUser() {
        FakeUser user = FakeUserService.addUser("user");

        assertThat(client.getUser(user.id(), user.token()))
                .hasValueSatisfying(found -> {
                    assertThat(found.id()).isEqualTo(user.id());
                    assertThat(found.role()).isEqualTo("user");
                });
        assertThat(FakeUserService.lastGetUserAuthorization()).isEqualTo("Bearer " + user.token());
    }

    @Test
    void getUserReturnsEmptyForAnUnknownUser() {
        FakeUser admin = FakeUserService.addUser("admin");

        assertThat(client.getUser(999_999, admin.token())).isEmpty();
    }

    @Test
    void grpcErrorsAreTranslatedToApplicationExceptions() {
        FakeUser user = FakeUserService.addUser("user");
        FakeUser other = FakeUserService.addUser("user");
        FakeUser auditor = FakeUserService.addUser("auditor");

        assertThatThrownBy(() -> client.getUser(user.id(), "bad-token")).isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> client.getUser(other.id(), user.token())).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> client.getUser(auditor.id(), auditor.token()))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void unreachableServerIsReportedAsServiceUnavailable() throws IOException {
        int deadPort;
        try (ServerSocket socket = new ServerSocket(0)) {
            deadPort = socket.getLocalPort();
        }
        UserServiceClient dead = new UserServiceClient("localhost", deadPort, 500);

        assertThatThrownBy(() -> dead.validateToken("x")).isInstanceOf(ServiceUnavailableException.class);
        assertThatThrownBy(() -> dead.getUser(1, "x")).isInstanceOf(ServiceUnavailableException.class);
    }
}
