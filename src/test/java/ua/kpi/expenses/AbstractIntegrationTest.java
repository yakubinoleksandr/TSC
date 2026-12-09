package ua.kpi.expenses;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Base class of all integration tests: one shared Spring context and one PostgreSQL database.
 * Provides helpers that register users, log them in and send authenticated requests.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfig.class)
@ActiveProfiles("test")
public abstract class AbstractIntegrationTest {

    protected static final String PASSWORD = "Passw0rd!123";

    /** A registered and logged-in test user. */
    protected record TestUser(long id, String name, String token) {
    }

    @Autowired
    protected MockMvc mockMvc;

    @Value("${app.bootstrap.admin.name}")
    private String adminName;

    @Value("${app.bootstrap.admin.password}")
    private String adminPassword;

    protected static String uniqueName(String prefix) {
        return prefix + "_" + UUID.randomUUID().toString().substring(0, 8);
    }

    protected static String bearer(String token) {
        return "Bearer " + token;
    }

    protected static String credentials(String name, String password) {
        return "{\"name\": \"" + name + "\", \"password\": \"" + password + "\"}";
    }

    protected static MockHttpServletRequestBuilder withToken(MockHttpServletRequestBuilder builder, String token) {
        return builder.header("Authorization", bearer(token));
    }

    protected static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder builder, String token,
                                                         String body) {
        return withToken(builder, token).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    protected long register(String name) throws Exception {
        String body = mockMvc.perform(post("/register").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(name, PASSWORD)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    protected String login(String name, String password) throws Exception {
        String body = mockMvc.perform(post("/login").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(name, password)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.access_token");
    }

    protected String adminToken() throws Exception {
        return login(adminName, adminPassword);
    }

    protected TestUser newUser(String prefix) throws Exception {
        String name = uniqueName(prefix);
        long id = register(name);
        return new TestUser(id, name, login(name, PASSWORD));
    }

    protected TestUser newAuditor(String prefix) throws Exception {
        TestUser user = newUser(prefix);
        mockMvc.perform(json(put("/user/" + user.id() + "/role"), adminToken(), "{\"role\": \"auditor\"}"))
                .andExpect(status().isOk());
        // the role is embedded in the token, so a fresh login is needed
        return new TestUser(user.id(), user.name(), login(user.name(), PASSWORD));
    }

    protected long createEntity(String token, String path, String body) throws Exception {
        String response = mockMvc.perform(json(post(path), token, body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    protected long createGlobalCategory(String name) throws Exception {
        return createEntity(adminToken(), "/category/global", "{\"name\": \"" + name + "\"}");
    }

    protected long createPersonalCategory(String token, String name) throws Exception {
        return createEntity(token, "/category", "{\"name\": \"" + name + "\"}");
    }

    protected long createRecord(String token, long categoryId, String amount) throws Exception {
        return createEntity(token, "/record", "{\"category_id\": " + categoryId + ", \"amount\": " + amount + "}");
    }
}
