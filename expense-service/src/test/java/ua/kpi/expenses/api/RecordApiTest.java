package ua.kpi.expenses.api;

import static org.assertj.core.api.Assertions.assertThat;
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
import ua.kpi.expenses.FakeUserService;
import ua.kpi.expenses.FakeUserService.FakeUser;

/**
 * End-to-end tests of the record endpoints as authenticated users.
 */
class RecordApiTest extends AbstractIntegrationTest {

    @Test
    void recordLifecycle() throws Exception {
        FakeUser user = newUser();
        long categoryId = createGlobalCategory("Transport-lifecycle");

        String body = mockMvc.perform(json(post("/record"), user,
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

        mockMvc.perform(withToken(get("/record/" + recordId), user))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.created_at").value("2026-11-28T10:00:00Z"));
        mockMvc.perform(withToken(delete("/record/" + recordId), user)).andExpect(status().isNoContent());
        mockMvc.perform(withToken(get("/record/" + recordId), user)).andExpect(status().isNotFound());
    }

    @Test
    void creatingARecordAsksTheUserServiceOverGrpcAndForwardsTheToken() throws Exception {
        FakeUser user = newUser();
        long categoryId = createGlobalCategory("Forwarding");

        createRecord(user, categoryId, "5");

        assertThat(FakeUserService.lastGetUserAuthorization()).isEqualTo("Bearer " + user.token());
    }

    @Test
    void recordCreatedAtDefaultsToNow() throws Exception {
        FakeUser user = newUser();
        long recordId = createRecord(user, createGlobalCategory("Health-now"), "10");

        mockMvc.perform(withToken(get("/record/" + recordId), user))
                .andExpect(jsonPath("$.created_at").isString());
    }

    @Test
    void recordValidation() throws Exception {
        FakeUser user = newUser();
        long categoryId = createGlobalCategory("Books-validation");

        mockMvc.perform(json(post("/record"), user, "{\"category_id\": " + categoryId + ", \"amount\": -5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"));
        mockMvc.perform(json(post("/record"), user, "{\"category_id\": " + categoryId + ", \"amount\": 1.234}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(post("/record"), user, "{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(post("/record"), user, "{broken"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(post("/record"), user, "{\"category_id\": 999999, \"amount\": 5}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void recordForAnUnknownUserIsNotFound() throws Exception {
        FakeUser admin = newAdmin();
        long categoryId = createGlobalCategory("Unknown-owner");

        mockMvc.perform(json(post("/record"), admin,
                        "{\"user_id\": 999999, \"category_id\": " + categoryId + ", \"amount\": 5}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("not_found"));
    }

    @Test
    void recordCanUseOwnPersonalCategoryButNotSomeoneElses() throws Exception {
        FakeUser owner = newUser();
        FakeUser intruder = newUser();
        long personalId = createPersonalCategory(owner, "Mine-only");

        createRecord(owner, personalId, "15");

        mockMvc.perform(json(post("/record"), intruder, "{\"category_id\": " + personalId + ", \"amount\": 15}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("not_found"));
    }

    @Test
    void recordFilteringByQueryParameters() throws Exception {
        FakeUser user = newUser();
        long food = createGlobalCategory("Food-filter");
        long fun = createGlobalCategory("Fun-filter");
        createRecord(user, food, "10");
        createRecord(user, fun, "20");
        createRecord(user, food, "30");

        mockMvc.perform(withToken(get("/record").param("user_id", String.valueOf(user.id())), user))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)));
        mockMvc.perform(withToken(get("/record").param("category_id", String.valueOf(food)), user))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));
        mockMvc.perform(withToken(get("/record")
                        .param("user_id", String.valueOf(user.id()))
                        .param("category_id", String.valueOf(fun)), user))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].amount").value(20.0));
    }

    @Test
    void recordListWithoutParametersReturnsBadRequest() throws Exception {
        mockMvc.perform(withToken(get("/record"), newUser()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"))
                .andExpect(jsonPath("$.message").value(
                        "At least one query parameter ('user_id' or 'category_id') is required for filtration"));
    }

    @Test
    void recordListWithNonNumericParameterReturnsBadRequest() throws Exception {
        mockMvc.perform(withToken(get("/record").param("user_id", "abc"), newUser()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"));
    }

    @Test
    void deletingCategoryCascadesToRecords() throws Exception {
        FakeUser user = newUser();
        long categoryId = createPersonalCategory(user, "Doomed");
        long recordId = createRecord(user, categoryId, "3");

        mockMvc.perform(withToken(delete("/category/" + categoryId), user)).andExpect(status().isNoContent());
        mockMvc.perform(withToken(get("/record/" + recordId), user)).andExpect(status().isNotFound());
    }
}
