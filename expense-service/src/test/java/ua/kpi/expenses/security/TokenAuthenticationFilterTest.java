package ua.kpi.expenses.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.ServerSocket;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import ua.kpi.expenses.FakeUserService;
import ua.kpi.expenses.FakeUserService.FakeUser;
import ua.kpi.expenses.client.UserServiceClient;

/**
 * Unit tests of the filter that authenticates requests through the User Service (no Spring context, no database).
 */
class TokenAuthenticationFilterTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private static int unusedPort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    private MockHttpServletResponse run(UserServiceClient client, String authorization) throws Exception {
        TokenAuthenticationFilter filter = new TokenAuthenticationFilter(client, mapper);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/category");
        if (authorization != null) {
            request.addHeader("Authorization", authorization);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }

    @Test
    void validTokenAuthenticatesTheCallerWithRoleAndToken() throws Exception {
        FakeUser admin = FakeUserService.addUser("admin");
        UserServiceClient client = new UserServiceClient("localhost", FakeUserService.port(), 2000);

        MockHttpServletResponse response = run(client, "Bearer " + admin.token());

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(authentication).isNotNull();
        assertThat(authentication.getPrincipal()).isEqualTo(new CurrentUser(admin.id(), Role.ADMIN, admin.token()));
        assertThat(authentication.getAuthorities()).extracting(Object::toString).containsExactly("ROLE_ADMIN");
    }

    @Test
    void rejectedTokenLeavesTheRequestAnonymous() throws Exception {
        UserServiceClient client = new UserServiceClient("localhost", FakeUserService.port(), 2000);

        MockHttpServletResponse response = run(client, "Bearer not-a-token");

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void missingOrNonBearerHeaderLeavesTheRequestAnonymous() throws Exception {
        UserServiceClient client = new UserServiceClient("localhost", FakeUserService.port(), 2000);

        run(client, null);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();

        run(client, "Basic dXNlcjpwYXNz");
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void unreachableUserServiceGives503WithJsonBody() throws Exception {
        UserServiceClient client = new UserServiceClient("localhost", unusedPort(), 500);

        MockHttpServletResponse response = run(client, "Bearer anything");

        assertThat(response.getStatus()).isEqualTo(503);
        assertThat(response.getContentType()).startsWith("application/json");
        assertThat(response.getContentAsString()).contains("\"error\":\"service_unavailable\"");
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }
}
