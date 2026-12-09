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
import ua.kpi.expenses.AbstractIntegrationTest;

/**
 * End-to-end tests of the business API (categories, records) as an authenticated regular user.
 */
class ResourceApiTest extends AbstractIntegrationTest {

    @Test
    void seededGlobalCategoriesAreVisible() throws Exception {
        TestUser user = newUser("seed");

        mockMvc.perform(withToken(get("/category"), user.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.name == 'Food')]", hasSize(1)));
    }

    @Test
    void globalCategoryHasNoOwner() throws Exception {
        mockMvc.perform(json(post("/category/global"), adminToken(), "{\"name\": \"Another global\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.name").value("Another global"))
                .andExpect(jsonPath("$.user_id").doesNotExist());
    }

    @Test
    void personalCategoryDefaultsToTheCaller() throws Exception {
        TestUser user = newUser("pc");

        mockMvc.perform(json(post("/category"), user.token(), "{\"name\": \"Mine\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user_id").value((int) user.id()));
        mockMvc.perform(json(post("/category"), user.token(),
                        "{\"name\": \"Explicit\", \"user_id\": " + user.id() + "}"))
                .andExpect(status().isCreated());
    }

    @Test
    void userSeesGlobalAndOwnPersonalCategories() throws Exception {
        TestUser owner = newUser("vis_owner");
        TestUser other = newUser("vis_other");
        long globalId = createGlobalCategory("Vis-global");
        long personalId = createPersonalCategory(owner.token(), "Vis-personal");

        mockMvc.perform(withToken(get("/category"), owner.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + globalId + ")]", hasSize(1)))
                .andExpect(jsonPath("$[?(@.id == " + personalId + ")]", hasSize(1)))
                .andExpect(jsonPath("$[?(@.id == " + personalId + ")].user_id").value((int) owner.id()));
        mockMvc.perform(withToken(get("/category"), other.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + globalId + ")]", hasSize(1)))
                .andExpect(jsonPath("$[?(@.id == " + personalId + ")]", hasSize(0)));
    }

    @Test
    void categoryValidation() throws Exception {
        TestUser user = newUser("cv");

        mockMvc.perform(json(post("/category"), user.token(), "{\"name\": \"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"));
        mockMvc.perform(json(post("/category"), user.token(), "{\"name\": \"Neg\", \"user_id\": -1}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(post("/category/global"), adminToken(), "{\"name\": \" \"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(withToken(get("/category").param("user_id", "abc"), user.token()))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(post("/category"), adminToken(), "{\"name\": \"Ghost\", \"user_id\": 999999}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void ownCategoryCanBeDeleted() throws Exception {
        TestUser user = newUser("cd");
        long id = createPersonalCategory(user.token(), "Temporary");

        mockMvc.perform(withToken(delete("/category/" + id), user.token())).andExpect(status().isNoContent());
        mockMvc.perform(withToken(delete("/category/" + id), user.token())).andExpect(status().isNotFound());
    }

    @Test
    void recordLifecycle() throws Exception {
        TestUser user = newUser("rl");
        long categoryId = createGlobalCategory("Transport-lifecycle");

        String body = mockMvc.perform(json(post("/record"), user.token(),
                        "{\"category_id\": " + categoryId
                                + ", \"amount\": 49.90, \"created_at\": \"2026-11-28T10:00:00Z\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.user_id").value((int) user.id()))
                .andExpect(jsonPath("$.category_id").value((int) categoryId))
                .andExpect(jsonPath("$.created_at").value("2026-11-28T10:00:00Z"))
                .andExpect(jsonPath("$.amount").value(49.90))
                .andReturn().getResponse().getContentAsString();
        long recordId = ((Number) JsonPath.read(body, "$.id")).longValue();

        mockMvc.perform(withToken(get("/record/" + recordId), user.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.created_at").value("2026-11-28T10:00:00Z"));
        mockMvc.perform(withToken(delete("/record/" + recordId), user.token()))
                .andExpect(status().isNoContent());
        mockMvc.perform(withToken(get("/record/" + recordId), user.token()))
                .andExpect(status().isNotFound());
    }

    @Test
    void recordCreatedAtDefaultsToNow() throws Exception {
        TestUser user = newUser("rn");
        long recordId = createRecord(user.token(), createGlobalCategory("Health-now"), "10");

        mockMvc.perform(withToken(get("/record/" + recordId), user.token()))
                .andExpect(jsonPath("$.created_at").isString());
    }

    @Test
    void recordValidation() throws Exception {
        TestUser user = newUser("rv");
        long categoryId = createGlobalCategory("Books-validation");

        mockMvc.perform(json(post("/record"), user.token(),
                        "{\"category_id\": " + categoryId + ", \"amount\": -5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"));
        mockMvc.perform(json(post("/record"), user.token(),
                        "{\"category_id\": " + categoryId + ", \"amount\": 1.234}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(post("/record"), user.token(), "{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(post("/record"), user.token(), "{broken"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(post("/record"), user.token(), "{\"category_id\": 999999, \"amount\": 5}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void recordCanUseOwnPersonalCategoryButNotSomeoneElses() throws Exception {
        TestUser owner = newUser("po");
        TestUser intruder = newUser("pi");
        long personalId = createPersonalCategory(owner.token(), "Mine-only");

        createRecord(owner.token(), personalId, "15");

        mockMvc.perform(json(post("/record"), intruder.token(),
                        "{\"category_id\": " + personalId + ", \"amount\": 15}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("not_found"));
    }

    @Test
    void recordFilteringByQueryParameters() throws Exception {
        TestUser user = newUser("filter");
        long food = createGlobalCategory("Food-filter");
        long fun = createGlobalCategory("Fun-filter");
        createRecord(user.token(), food, "10");
        createRecord(user.token(), fun, "20");
        createRecord(user.token(), food, "30");

        mockMvc.perform(withToken(get("/record").param("user_id", String.valueOf(user.id())), user.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)));
        mockMvc.perform(withToken(get("/record").param("category_id", String.valueOf(food)), user.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));
        mockMvc.perform(withToken(get("/record")
                        .param("user_id", String.valueOf(user.id()))
                        .param("category_id", String.valueOf(fun)), user.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].amount").value(20.0));
    }

    @Test
    void recordListWithoutParametersReturnsBadRequest() throws Exception {
        TestUser user = newUser("np");

        mockMvc.perform(withToken(get("/record"), user.token()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"))
                .andExpect(jsonPath("$.message").value(
                        "At least one query parameter ('user_id' or 'category_id') is required for filtration"));
    }

    @Test
    void recordListWithNonNumericParameterReturnsBadRequest() throws Exception {
        TestUser user = newUser("nn");

        mockMvc.perform(withToken(get("/record").param("user_id", "abc"), user.token()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"));
    }

    @Test
    void deletingCategoryCascadesToRecords() throws Exception {
        TestUser user = newUser("cc");
        long categoryId = createPersonalCategory(user.token(), "Doomed");
        long recordId = createRecord(user.token(), categoryId, "3");

        mockMvc.perform(withToken(delete("/category/" + categoryId), user.token()))
                .andExpect(status().isNoContent());
        mockMvc.perform(withToken(get("/record/" + recordId), user.token()))
                .andExpect(status().isNotFound());
    }
}
