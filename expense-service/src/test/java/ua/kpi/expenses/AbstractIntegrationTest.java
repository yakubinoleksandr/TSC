package ua.kpi.expenses;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import ua.kpi.expenses.FakeUserService.FakeUser;

/**
 * Base class of the integration tests: one shared Spring context, one PostgreSQL database and a fake
 * User Service (real gRPC server) that stands in for the other microservice.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfig.class)
@ActiveProfiles("test")
public abstract class AbstractIntegrationTest {

    @Autowired
    protected MockMvc mockMvc;

    @DynamicPropertySource
    static void userServiceProperties(DynamicPropertyRegistry registry) {
        registry.add("app.user-service.grpc.port", FakeUserService::port);
    }

    protected static FakeUser newUser() {
        return FakeUserService.addUser("user");
    }

    protected static FakeUser newAuditor() {
        return FakeUserService.addUser("auditor");
    }

    protected static FakeUser newAdmin() {
        return FakeUserService.addUser("admin");
    }

    protected static MockHttpServletRequestBuilder withToken(MockHttpServletRequestBuilder builder, FakeUser user) {
        return builder.header("Authorization", "Bearer " + user.token());
    }

    protected static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder builder, FakeUser user,
                                                         String body) {
        return withToken(builder, user).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    protected long createEntity(FakeUser user, String path, String body) throws Exception {
        String response = mockMvc.perform(json(post(path), user, body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    protected long createGlobalCategory(String name) throws Exception {
        return createEntity(newAdmin(), "/category/global", "{\"name\": \"" + name + "\"}");
    }

    protected long createPersonalCategory(FakeUser user, String name) throws Exception {
        return createEntity(user, "/category", "{\"name\": \"" + name + "\"}");
    }

    protected long createRecord(FakeUser user, long categoryId, String amount) throws Exception {
        return createEntity(user, "/record", "{\"category_id\": " + categoryId + ", \"amount\": " + amount + "}");
    }
}
