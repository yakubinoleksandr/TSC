package ua.kpi.users.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Metadata;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.MetadataUtils;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import ua.kpi.grpc.auth.AuthServiceGrpc;
import ua.kpi.grpc.auth.GetUserRequest;
import ua.kpi.grpc.auth.GetUserResponse;
import ua.kpi.grpc.auth.ValidateTokenRequest;
import ua.kpi.grpc.auth.ValidateTokenResponse;
import ua.kpi.users.AbstractIntegrationTest;

/**
 * End-to-end tests of the gRPC AuthService over a real channel: token validation, user lookup
 * and the role / token checks of {@link RbacServerInterceptor}.
 */
class AuthGrpcTest extends AbstractIntegrationTest {

    private static final Metadata.Key<String> AUTHORIZATION =
            Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER);

    @Autowired
    private GrpcServerLifecycle grpcServer;

    private final List<ManagedChannel> channels = new ArrayList<>();

    @AfterEach
    void closeChannel() {
        channels.forEach(ManagedChannel::shutdownNow);
        channels.clear();
    }

    private AuthServiceGrpc.AuthServiceBlockingStub stub() {
        ManagedChannel channel = ManagedChannelBuilder.forAddress("localhost", grpcServer.getPort())
                .usePlaintext().build();
        channels.add(channel);
        return AuthServiceGrpc.newBlockingStub(channel);
    }

    private AuthServiceGrpc.AuthServiceBlockingStub stubWithToken(String token) {
        Metadata metadata = new Metadata();
        metadata.put(AUTHORIZATION, "Bearer " + token);
        return stub().withInterceptors(MetadataUtils.newAttachHeadersInterceptor(metadata));
    }

    private static GetUserRequest user(long id) {
        return GetUserRequest.newBuilder().setUserId(id).build();
    }

    private static Status.Code codeOf(Runnable call) {
        try {
            call.run();
        } catch (StatusRuntimeException ex) {
            return ex.getStatus().getCode();
        }
        return Status.Code.OK;
    }

    // ---------- ValidateToken (public method, token in the request body)

    @Test
    void validateTokenAcceptsAValidTokenAndReturnsUserAndRoles() throws Exception {
        TestUser user = newUser("grpc_valid");

        ValidateTokenResponse response = stub().validateToken(
                ValidateTokenRequest.newBuilder().setToken(user.token()).build());

        assertThat(response.getIsValid()).isTrue();
        assertThat(response.getUserId()).isEqualTo(String.valueOf(user.id()));
        assertThat(response.getRolesList()).containsExactly("user");
    }

    @Test
    void validateTokenRejectsGarbage() {
        ValidateTokenResponse response = stub().validateToken(
                ValidateTokenRequest.newBuilder().setToken("not-a-token").build());

        assertThat(response.getIsValid()).isFalse();
        assertThat(response.getUserId()).isEmpty();
        assertThat(response.getRolesList()).isEmpty();
    }

    @Test
    void validateTokenRejectsTokenOfDeletedUser() throws Exception {
        TestUser user = newUser("grpc_deleted");
        mockMvc.perform(withToken(delete("/user/" + user.id()), adminToken()))
                .andExpect(status().isNoContent());

        ValidateTokenResponse response = stub().validateToken(
                ValidateTokenRequest.newBuilder().setToken(user.token()).build());

        assertThat(response.getIsValid()).isFalse();
    }

    // ---------- GetUser (token in metadata, roles user/admin)

    @Test
    void getUserReturnsExistenceAndRoleForTheCallerHimself() throws Exception {
        TestUser user = newUser("grpc_self");

        GetUserResponse response = stubWithToken(user.token()).getUser(user(user.id()));

        assertThat(response.getExists()).isTrue();
        assertThat(response.getUserId()).isEqualTo(user.id());
        assertThat(response.getName()).isEqualTo(user.name());
        assertThat(response.getRole()).isEqualTo("user");
    }

    @Test
    void getUserWithoutTokenInMetadataIsUnauthenticated() throws Exception {
        TestUser user = newUser("grpc_nometa");

        Status.Code code = codeOf(() -> stub().getUser(user(user.id())));

        assertThat(code).isEqualTo(Status.Code.UNAUTHENTICATED);
    }

    @Test
    void getUserWithInvalidTokenIsUnauthenticated() throws Exception {
        TestUser user = newUser("grpc_badtoken");

        Status.Code code = codeOf(() -> stubWithToken("garbage.token.value").getUser(user(user.id())));

        assertThat(code).isEqualTo(Status.Code.UNAUTHENTICATED);
    }

    @Test
    void getUserIsDeniedForAuditorsByTheRbacInterceptor() throws Exception {
        TestUser auditor = newAuditor("grpc_auditor");

        Status.Code code = codeOf(() -> stubWithToken(auditor.token()).getUser(user(auditor.id())));

        assertThat(code).isEqualTo(Status.Code.PERMISSION_DENIED);
    }

    @Test
    void regularUserCannotLookUpSomebodyElse() throws Exception {
        TestUser user = newUser("grpc_user");
        TestUser other = newUser("grpc_other");

        Status.Code code = codeOf(() -> stubWithToken(user.token()).getUser(user(other.id())));

        assertThat(code).isEqualTo(Status.Code.PERMISSION_DENIED);
    }

    @Test
    void adminCanLookUpAnybodyAndLearnsWhenAUserDoesNotExist() throws Exception {
        TestUser user = newUser("grpc_target");
        String admin = adminToken();

        GetUserResponse existing = stubWithToken(admin).getUser(user(user.id()));
        GetUserResponse missing = stubWithToken(admin).getUser(user(999_999));

        assertThat(existing.getExists()).isTrue();
        assertThat(existing.getRole()).isEqualTo("user");
        assertThat(missing.getExists()).isFalse();
    }
}
