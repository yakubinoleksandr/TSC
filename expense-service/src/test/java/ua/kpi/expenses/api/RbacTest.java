package ua.kpi.expenses.api;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import ua.kpi.expenses.AbstractIntegrationTest;
import ua.kpi.expenses.FakeUserService.FakeUser;

/**
 * End-to-end tests of the access matrix of the Expense Service: user / auditor / admin.
 */
class RbacTest extends AbstractIntegrationTest {

    @Test
    void globalCategoriesCanOnlyBeManagedByAdmin() throws Exception {
        FakeUser user = newUser();
        FakeUser auditor = newAuditor();
        FakeUser admin = newAdmin();

        mockMvc.perform(json(post("/category/global"), user, "{\"name\": \"Global\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("forbidden"))
                .andExpect(jsonPath("$.message").value("Access denied: insufficient privileges"));
        mockMvc.perform(json(post("/category/global"), auditor, "{\"name\": \"Global\"}"))
                .andExpect(status().isForbidden());

        long globalId = createEntity(admin, "/category/global", "{\"name\": \"Admin-made global\"}");

        mockMvc.perform(withToken(delete("/category/" + globalId), user)).andExpect(status().isForbidden());
        mockMvc.perform(withToken(delete("/category/" + globalId), auditor)).andExpect(status().isForbidden());
        mockMvc.perform(withToken(delete("/category/" + globalId), admin)).andExpect(status().isNoContent());
    }

    @Test
    void everyRoleCanViewGlobalCategories() throws Exception {
        long globalId = createGlobalCategory("Visible to all");

        for (FakeUser caller : new FakeUser[] {newUser(), newAuditor(), newAdmin()}) {
            mockMvc.perform(withToken(get("/category"), caller))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.id == " + globalId + ")]", hasSize(1)));
        }
    }

    @Test
    void personalCategoriesUserOwnAuditorReadOnlyAdminFull() throws Exception {
        FakeUser user = newUser();
        FakeUser other = newUser();
        FakeUser auditor = newAuditor();
        FakeUser admin = newAdmin();

        long own = createPersonalCategory(user, "Own hobby");

        mockMvc.perform(json(post("/category"), auditor, "{\"name\": \"Nope\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(json(post("/category"), user, "{\"name\": \"Sneaky\", \"user_id\": " + other.id() + "}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(json(post("/category"), admin, "{\"name\": \"By admin\", \"user_id\": " + other.id() + "}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user_id").value((int) other.id()));

        mockMvc.perform(withToken(get("/category").param("user_id", String.valueOf(user.id())), other))
                .andExpect(status().isNotFound());

        mockMvc.perform(withToken(delete("/category/" + own), other)).andExpect(status().isNotFound());
        mockMvc.perform(withToken(delete("/category/" + own), auditor)).andExpect(status().isForbidden());
        mockMvc.perform(withToken(delete("/category/" + own), user)).andExpect(status().isNoContent());
    }

    @Test
    void auditorIsReadOnlyForRecords() throws Exception {
        FakeUser user = newUser();
        FakeUser auditor = newAuditor();
        long globalId = createGlobalCategory("Auditor-test");
        long recordId = createRecord(user, globalId, "12.50");

        mockMvc.perform(json(post("/record"), auditor, "{\"category_id\": " + globalId + ", \"amount\": 5}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("forbidden"));
        mockMvc.perform(withToken(delete("/record/" + recordId), auditor)).andExpect(status().isForbidden());

        mockMvc.perform(withToken(get("/record/" + recordId), auditor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user_id").value((int) user.id()));
        mockMvc.perform(withToken(get("/record").param("user_id", String.valueOf(user.id())), auditor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void userCannotTouchForeignRecords() throws Exception {
        FakeUser owner = newUser();
        FakeUser intruder = newUser();
        long globalId = createGlobalCategory("Foreign-test");
        long recordId = createRecord(owner, globalId, "20");

        mockMvc.perform(withToken(get("/record/" + recordId), intruder)).andExpect(status().isNotFound());
        mockMvc.perform(withToken(delete("/record/" + recordId), intruder)).andExpect(status().isNotFound());
        mockMvc.perform(json(post("/record"), intruder,
                        "{\"user_id\": " + owner.id() + ", \"category_id\": " + globalId + ", \"amount\": 1}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(withToken(get("/record").param("user_id", String.valueOf(owner.id())), intruder))
                .andExpect(status().isNotFound());
        mockMvc.perform(withToken(get("/record/" + recordId), owner)).andExpect(status().isOk());
    }

    @Test
    void userFilteringByCategoryOnlySeesOwnRecords() throws Exception {
        FakeUser first = newUser();
        FakeUser second = newUser();
        FakeUser admin = newAdmin();
        long globalId = createGlobalCategory("Shared-filter");
        createRecord(first, globalId, "10");
        createRecord(second, globalId, "20");
        createRecord(second, globalId, "30");

        mockMvc.perform(withToken(get("/record").param("category_id", String.valueOf(globalId)), first))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
        mockMvc.perform(withToken(get("/record").param("category_id", String.valueOf(globalId)), admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)));
    }

    @Test
    void adminHasFullAccessToRecords() throws Exception {
        FakeUser user = newUser();
        FakeUser admin = newAdmin();
        long globalId = createGlobalCategory("Admin-full");
        long recordId = createRecord(user, globalId, "99");

        long onBehalf = createEntity(admin, "/record",
                "{\"user_id\": " + user.id() + ", \"category_id\": " + globalId + ", \"amount\": 7}");

        mockMvc.perform(withToken(get("/record/" + recordId), admin)).andExpect(status().isOk());
        mockMvc.perform(withToken(delete("/record/" + recordId), admin)).andExpect(status().isNoContent());
        mockMvc.perform(withToken(delete("/record/" + onBehalf), admin)).andExpect(status().isNoContent());
        mockMvc.perform(withToken(get("/record/" + recordId), user)).andExpect(status().isNotFound());
    }
}
