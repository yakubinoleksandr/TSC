package ua.kpi.expenses.api;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class RestApiTest {

    @Autowired
    private MockMvc mockMvc;

    private long createEntity(String path, String json) throws Exception {
        String body = mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private long createUser(String name) throws Exception {
        return createEntity("/user", "{\"name\": \"" + name + "\"}");
    }

    private long createCategory(String name) throws Exception {
        return createEntity("/category", "{\"name\": \"" + name + "\"}");
    }

    private long createRecord(long userId, long categoryId, String amount) throws Exception {
        return createEntity("/record", "{\"user_id\": " + userId + ", \"category_id\": " + categoryId
                + ", \"amount\": " + amount + "}");
    }

    @Test
    void userLifecycle() throws Exception {
        mockMvc.perform(post("/user").contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"Olena\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.name").value("Olena"))
                .andExpect(jsonPath("$.id").isNumber());

        long id = createUser("Taras");

        mockMvc.perform(get("/user/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Taras"));
        mockMvc.perform(get("/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
        mockMvc.perform(delete("/user/" + id)).andExpect(status().isNoContent());
        mockMvc.perform(get("/user/" + id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("not_found"));
        mockMvc.perform(delete("/user/" + id)).andExpect(status().isNotFound());
    }

    @Test
    void userWithBlankNameIsRejected() throws Exception {
        mockMvc.perform(post("/user").contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"));
        mockMvc.perform(post("/user").contentType(MediaType.APPLICATION_JSON).content("{broken"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"));
    }

    @Test
    void categoryLifecycle() throws Exception {
        long id = createCategory("Food");

        mockMvc.perform(get("/category"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
        mockMvc.perform(delete("/category/" + id)).andExpect(status().isNoContent());
        mockMvc.perform(delete("/category/" + id)).andExpect(status().isNotFound());
    }

    @Test
    void recordLifecycle() throws Exception {
        long userId = createUser("Iryna");
        long categoryId = createCategory("Transport");

        String body = mockMvc.perform(post("/record").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"user_id\": " + userId + ", \"category_id\": " + categoryId
                                + ", \"amount\": 49.90, \"created_at\": \"2026-11-28T10:00:00Z\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user_id").value(userId))
                .andExpect(jsonPath("$.category_id").value(categoryId))
                .andExpect(jsonPath("$.created_at").value("2026-11-28T10:00:00Z"))
                .andExpect(jsonPath("$.amount").value(49.90))
                .andReturn().getResponse().getContentAsString();
        long recordId = ((Number) JsonPath.read(body, "$.id")).longValue();

        mockMvc.perform(get("/record/" + recordId)).andExpect(status().isOk());
        mockMvc.perform(delete("/record/" + recordId)).andExpect(status().isNoContent());
        mockMvc.perform(get("/record/" + recordId)).andExpect(status().isNotFound());
    }

    @Test
    void recordCreatedAtDefaultsToNow() throws Exception {
        long userId = createUser("Petro");
        long categoryId = createCategory("Health");
        long recordId = createRecord(userId, categoryId, "10");

        mockMvc.perform(get("/record/" + recordId))
                .andExpect(jsonPath("$.created_at").isString());
    }

    @Test
    void recordValidation() throws Exception {
        long userId = createUser("Maryna");
        long categoryId = createCategory("Books");

        mockMvc.perform(post("/record").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"user_id\": " + userId + ", \"category_id\": " + categoryId
                                + ", \"amount\": -5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"));
        mockMvc.perform(post("/record").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/record").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"user_id\": 999999, \"category_id\": " + categoryId + ", \"amount\": 5}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/record").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"user_id\": " + userId + ", \"category_id\": 999999, \"amount\": 5}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void recordFilteringByQueryParameters() throws Exception {
        long user1 = createUser("A");
        long user2 = createUser("B");
        long food = createCategory("Food");
        long fun = createCategory("Fun");
        createRecord(user1, food, "10");
        createRecord(user1, fun, "20");
        createRecord(user2, food, "30");

        mockMvc.perform(get("/record").param("user_id", String.valueOf(user1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));
        mockMvc.perform(get("/record").param("category_id", String.valueOf(food)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));
        mockMvc.perform(get("/record")
                        .param("user_id", String.valueOf(user1))
                        .param("category_id", String.valueOf(food)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].amount").value(10));
    }

    @Test
    void recordListWithoutParametersReturnsBadRequest() throws Exception {
        mockMvc.perform(get("/record"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"))
                .andExpect(jsonPath("$.message").value(
                        "At least one query parameter ('user_id' or 'category_id') is required for filtration"));
    }

    @Test
    void recordListWithNonNumericParameterReturnsBadRequest() throws Exception {
        mockMvc.perform(get("/record").param("user_id", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"));
    }

    @Test
    void deletingUserRemovesTheirRecords() throws Exception {
        long userId = createUser("Cascade");
        long categoryId = createCategory("Cascade cat");
        createRecord(userId, categoryId, "1");

        mockMvc.perform(delete("/user/" + userId)).andExpect(status().isNoContent());
        mockMvc.perform(get("/record").param("category_id", String.valueOf(categoryId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }
}
