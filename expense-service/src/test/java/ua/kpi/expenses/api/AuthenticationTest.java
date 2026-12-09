package ua.kpi.expenses.api;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import ua.kpi.expenses.AbstractIntegrationTest;
import ua.kpi.expenses.FakeUserService;
import ua.kpi.expenses.FakeUserService.FakeUser;

/**
 * End-to-end tests of authentication, which this service delegates to the User Service over gRPC.
 */
class AuthenticationTest extends AbstractIntegrationTest {

    @Test
    void endpointsWithoutTokenGive401() throws Exception {
        mockMvc.perform(get("/category"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", containsString("Bearer")))
                .andExpect(jsonPath("$.error").value("unauthorized"));
        mockMvc.perform(get("/record").param("user_id", "1")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/rpc").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tokenRejectedByTheUserServiceGives401() throws Exception {
        mockMvc.perform(get("/category").header("Authorization", "Bearer garbage"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("unauthorized"));
        mockMvc.perform(get("/category").header("Authorization", "Basic dXNlcjpwYXNz"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tokenOfADeletedUserGives401() throws Exception {
        FakeUser user = newUser();
        mockMvc.perform(withToken(get("/category"), user)).andExpect(status().isOk());

        FakeUserService.removeUser(user.id());

        mockMvc.perform(withToken(get("/category"), user)).andExpect(status().isUnauthorized());
    }

    @Test
    void healthEndpointsArePublic() throws Exception {
        mockMvc.perform(get("/healthz/live")).andExpect(status().isOk());
        mockMvc.perform(get("/healthz/ready")).andExpect(status().isOk());
    }
}
