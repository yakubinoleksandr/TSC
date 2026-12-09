package ua.kpi.expenses.api;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import ua.kpi.expenses.AbstractIntegrationTest;
import ua.kpi.expenses.FakeUserService;
import ua.kpi.expenses.FakeUserService.FakeUser;

/**
 * End-to-end tests of the category endpoints (global and personal categories).
 */
class CategoryApiTest extends AbstractIntegrationTest {

    @Test
    void seededGlobalCategoriesAreVisible() throws Exception {
        FakeUser user = newUser();

        mockMvc.perform(withToken(get("/category"), user))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.name == 'Food')]", hasSize(1)));
    }

    @Test
    void adminCreatesGlobalCategoryWithoutOwner() throws Exception {
        mockMvc.perform(json(post("/category/global"), newAdmin(), "{\"name\": \"Another global\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.name").value("Another global"))
                .andExpect(jsonPath("$.user_id").doesNotExist());
    }

    @Test
    void personalCategoryDefaultsToTheCaller() throws Exception {
        FakeUser user = newUser();

        mockMvc.perform(json(post("/category"), user, "{\"name\": \"Mine\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user_id").value((int) user.id()));
        mockMvc.perform(json(post("/category"), user, "{\"name\": \"Explicit\", \"user_id\": " + user.id() + "}"))
                .andExpect(status().isCreated());
    }

    @Test
    void userSeesGlobalAndOwnPersonalCategoriesOnly() throws Exception {
        FakeUser owner = newUser();
        FakeUser other = newUser();
        long globalId = createGlobalCategory("Vis-global");
        long personalId = createPersonalCategory(owner, "Vis-personal");

        mockMvc.perform(withToken(get("/category"), owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + globalId + ")]", hasSize(1)))
                .andExpect(jsonPath("$[?(@.id == " + personalId + ")]", hasSize(1)))
                .andExpect(jsonPath("$[?(@.id == " + personalId + ")].user_id").value((int) owner.id()));
        mockMvc.perform(withToken(get("/category"), other))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + globalId + ")]", hasSize(1)))
                .andExpect(jsonPath("$[?(@.id == " + personalId + ")]", hasSize(0)));
    }

    @Test
    void auditorAndAdminCanViewPersonalCategoriesOfAUser() throws Exception {
        FakeUser owner = newUser();
        long personalId = createPersonalCategory(owner, "Seen-by-staff");

        for (FakeUser staff : new FakeUser[] {newAuditor(), newAdmin()}) {
            mockMvc.perform(withToken(get("/category").param("user_id", String.valueOf(owner.id())), staff))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.id == " + personalId + ")]", hasSize(1)));
            mockMvc.perform(withToken(get("/category"), staff))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.id == " + personalId + ")]", hasSize(0)));
        }
    }

    @Test
    void adminCreatesPersonalCategoryForAnotherUserAndTheTokenIsForwardedToTheUserService() throws Exception {
        FakeUser admin = newAdmin();
        FakeUser target = newUser();

        mockMvc.perform(json(post("/category"), admin,
                        "{\"name\": \"By admin\", \"user_id\": " + target.id() + "}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user_id").value((int) target.id()));

        org.assertj.core.api.Assertions.assertThat(FakeUserService.lastGetUserAuthorization())
                .isEqualTo("Bearer " + admin.token());
    }

    @Test
    void categoryValidationAndLookup() throws Exception {
        FakeUser user = newUser();
        FakeUser admin = newAdmin();

        mockMvc.perform(json(post("/category"), user, "{\"name\": \"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"));
        mockMvc.perform(json(post("/category"), user, "{\"name\": \"Neg\", \"user_id\": -1}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(post("/category/global"), admin, "{\"name\": \" \"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(withToken(get("/category").param("user_id", "abc"), user))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(post("/category"), admin, "{\"name\": \"Ghost\", \"user_id\": 999999}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("not_found"));
    }

    @Test
    void ownCategoryCanBeDeletedOnce() throws Exception {
        FakeUser user = newUser();
        long id = createPersonalCategory(user, "Temporary");

        mockMvc.perform(withToken(delete("/category/" + id), user)).andExpect(status().isNoContent());
        mockMvc.perform(withToken(delete("/category/" + id), user)).andExpect(status().isNotFound());
    }
}
