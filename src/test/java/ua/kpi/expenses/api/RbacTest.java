package ua.kpi.expenses.api;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import ua.kpi.expenses.AbstractIntegrationTest;

/**
 * End-to-end tests of the access matrix: user / auditor / admin.
 */
class RbacTest extends AbstractIntegrationTest {

    // ---------- GET /users

    @Test
    void userListIsForbiddenForUserAllowedForAuditorAndAdmin() throws Exception {
        TestUser user = newUser("rbac_user");
        TestUser auditor = newAuditor("rbac_aud");

        mockMvc.perform(withToken(get("/users"), user.token()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("forbidden"))
                .andExpect(jsonPath("$.message").value("Access denied: insufficient privileges"));
        mockMvc.perform(withToken(get("/users"), auditor.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
        mockMvc.perform(withToken(get("/users"), adminToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }

    // ---------- GET /user/{id}

    @Test
    void profileUserSeesOnlySelfAuditorAndAdminSeeAnybody() throws Exception {
        TestUser user = newUser("prof_user");
        TestUser other = newUser("prof_other");
        TestUser auditor = newAuditor("prof_aud");

        mockMvc.perform(withToken(get("/user/" + user.id()), user.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value(user.name()));
        mockMvc.perform(withToken(get("/user/" + other.id()), user.token()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("not_found"));
        mockMvc.perform(withToken(get("/user/" + user.id()), auditor.token()))
                .andExpect(status().isOk());
        mockMvc.perform(withToken(get("/user/" + user.id()), adminToken()))
                .andExpect(status().isOk());
        mockMvc.perform(withToken(get("/user/999999"), adminToken()))
                .andExpect(status().isNotFound());
    }

    // ---------- DELETE /user, PUT /user/{id}/role

    @Test
    void onlyAdminCanDeleteUsers() throws Exception {
        TestUser user = newUser("del_user");
        TestUser auditor = newAuditor("del_aud");
        TestUser victim = newUser("del_victim");

        mockMvc.perform(withToken(delete("/user/" + victim.id()), user.token()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("forbidden"));
        mockMvc.perform(withToken(delete("/user/" + victim.id()), auditor.token()))
                .andExpect(status().isForbidden());
        mockMvc.perform(withToken(delete("/user/" + victim.id()), adminToken()))
                .andExpect(status().isNoContent());
        mockMvc.perform(withToken(delete("/user/" + victim.id()), adminToken()))
                .andExpect(status().isNotFound());
    }

    @Test
    void onlyAdminCanChangeRoles() throws Exception {
        TestUser user = newUser("role_user");
        TestUser target = newUser("role_target");
        TestUser auditor = newAuditor("role_aud");

        mockMvc.perform(json(put("/user/" + target.id() + "/role"), user.token(), "{\"role\": \"admin\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(json(put("/user/" + target.id() + "/role"), auditor.token(), "{\"role\": \"admin\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(json(put("/user/" + target.id() + "/role"), adminToken(), "{\"role\": \"auditor\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("auditor"));
        mockMvc.perform(json(put("/user/" + target.id() + "/role"), adminToken(), "{\"role\": \"superman\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(json(put("/user/999999/role"), adminToken(), "{\"role\": \"user\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void promotedUserGetsNewPrivilegesAfterNextLogin() throws Exception {
        TestUser user = newUser("promo");
        mockMvc.perform(withToken(get("/users"), user.token())).andExpect(status().isForbidden());

        mockMvc.perform(json(put("/user/" + user.id() + "/role"), adminToken(), "{\"role\": \"auditor\"}"))
                .andExpect(status().isOk());
        String fresh = login(user.name(), PASSWORD);

        mockMvc.perform(withToken(get("/users"), fresh)).andExpect(status().isOk());
    }

    // ---------- Global categories

    @Test
    void globalCategoriesCanOnlyBeManagedByAdmin() throws Exception {
        TestUser user = newUser("glob_user");
        TestUser auditor = newAuditor("glob_aud");

        mockMvc.perform(json(post("/category/global"), user.token(), "{\"name\": \"Global\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("forbidden"));
        mockMvc.perform(json(post("/category/global"), auditor.token(), "{\"name\": \"Global\"}"))
                .andExpect(status().isForbidden());

        long globalId = createGlobalCategory("Admin-made global");

        mockMvc.perform(withToken(delete("/category/" + globalId), user.token()))
                .andExpect(status().isForbidden());
        mockMvc.perform(withToken(delete("/category/" + globalId), auditor.token()))
                .andExpect(status().isForbidden());
        mockMvc.perform(withToken(delete("/category/" + globalId), adminToken()))
                .andExpect(status().isNoContent());
    }

    @Test
    void everyRoleCanViewGlobalCategories() throws Exception {
        TestUser user = newUser("view_user");
        TestUser auditor = newAuditor("view_aud");
        long globalId = createGlobalCategory("Visible to all");

        for (String token : new String[] {user.token(), auditor.token(), adminToken()}) {
            mockMvc.perform(withToken(get("/category"), token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.id == " + globalId + ")]", hasSize(1)));
        }
    }

    // ---------- Personal categories

    @Test
    void personalCategoriesUserOwnAuditorReadOnlyAdminFull() throws Exception {
        TestUser user = newUser("pers_user");
        TestUser other = newUser("pers_other");
        TestUser auditor = newAuditor("pers_aud");

        long own = createPersonalCategory(user.token(), "Own hobby");

        // auditor cannot create
        mockMvc.perform(json(post("/category"), auditor.token(), "{\"name\": \"Nope\"}"))
                .andExpect(status().isForbidden());
        // user cannot create for somebody else
        mockMvc.perform(json(post("/category"), user.token(),
                        "{\"name\": \"Sneaky\", \"user_id\": " + other.id() + "}"))
                .andExpect(status().isNotFound());
        // admin can create for anybody
        mockMvc.perform(json(post("/category"), adminToken(),
                        "{\"name\": \"By admin\", \"user_id\": " + other.id() + "}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user_id").value((int) other.id()));

        // auditor and admin can view personal categories of a user
        for (String token : new String[] {auditor.token(), adminToken()}) {
            mockMvc.perform(withToken(get("/category").param("user_id", String.valueOf(user.id())), token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.id == " + own + ")]", hasSize(1)));
        }
        // another user cannot see it, and cannot ask for it
        mockMvc.perform(withToken(get("/category"), other.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + own + ")]", hasSize(0)));
        mockMvc.perform(withToken(get("/category").param("user_id", String.valueOf(user.id())), other.token()))
                .andExpect(status().isNotFound());

        // deletion: foreign user 404, auditor 403, owner 204
        mockMvc.perform(withToken(delete("/category/" + own), other.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(withToken(delete("/category/" + own), auditor.token()))
                .andExpect(status().isForbidden());
        mockMvc.perform(withToken(delete("/category/" + own), user.token()))
                .andExpect(status().isNoContent());
    }

    // ---------- Records

    @Test
    void auditorIsReadOnlyForRecords() throws Exception {
        TestUser user = newUser("ro_user");
        TestUser auditor = newAuditor("ro_aud");
        long globalId = createGlobalCategory("Auditor-test");
        long recordId = createRecord(user.token(), globalId, "12.50");

        mockMvc.perform(json(post("/record"), auditor.token(),
                        "{\"category_id\": " + globalId + ", \"amount\": 5}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("forbidden"));
        mockMvc.perform(withToken(delete("/record/" + recordId), auditor.token()))
                .andExpect(status().isForbidden());

        mockMvc.perform(withToken(get("/record/" + recordId), auditor.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user_id").value((int) user.id()));
        mockMvc.perform(withToken(get("/record").param("user_id", String.valueOf(user.id())), auditor.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void userCannotTouchForeignRecords() throws Exception {
        TestUser owner = newUser("rec_owner");
        TestUser intruder = newUser("rec_intruder");
        long globalId = createGlobalCategory("Foreign-test");
        long recordId = createRecord(owner.token(), globalId, "20");

        mockMvc.perform(withToken(get("/record/" + recordId), intruder.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(withToken(delete("/record/" + recordId), intruder.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(json(post("/record"), intruder.token(),
                        "{\"user_id\": " + owner.id() + ", \"category_id\": " + globalId + ", \"amount\": 1}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(withToken(get("/record").param("user_id", String.valueOf(owner.id())), intruder.token()))
                .andExpect(status().isNotFound());
        // the record is untouched
        mockMvc.perform(withToken(get("/record/" + recordId), owner.token()))
                .andExpect(status().isOk());
    }

    @Test
    void userFilteringByCategoryOnlySeesOwnRecords() throws Exception {
        TestUser first = newUser("flt_first");
        TestUser second = newUser("flt_second");
        long globalId = createGlobalCategory("Shared-filter");
        createRecord(first.token(), globalId, "10");
        createRecord(second.token(), globalId, "20");
        createRecord(second.token(), globalId, "30");

        mockMvc.perform(withToken(get("/record").param("category_id", String.valueOf(globalId)), first.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
        mockMvc.perform(withToken(get("/record").param("category_id", String.valueOf(globalId)), adminToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)));
    }

    @Test
    void adminHasFullAccessToRecords() throws Exception {
        TestUser user = newUser("adm_user");
        long globalId = createGlobalCategory("Admin-full");
        long recordId = createRecord(user.token(), globalId, "99");

        // admin creates a record on behalf of a user
        long onBehalf = createEntity(adminToken(), "/record",
                "{\"user_id\": " + user.id() + ", \"category_id\": " + globalId + ", \"amount\": 7}");

        mockMvc.perform(withToken(get("/record/" + recordId), adminToken()))
                .andExpect(status().isOk());
        mockMvc.perform(withToken(delete("/record/" + recordId), adminToken()))
                .andExpect(status().isNoContent());
        mockMvc.perform(withToken(delete("/record/" + onBehalf), adminToken()))
                .andExpect(status().isNoContent());
        mockMvc.perform(withToken(get("/record/" + recordId), user.token()))
                .andExpect(status().isNotFound());
    }

    @Test
    void deletedUserLosesPersonalDataButNotGlobalCategories() throws Exception {
        TestUser user = newUser("gone");
        long personalId = createPersonalCategory(user.token(), "Gone personal");
        long globalId = createGlobalCategory("Survives");
        createRecord(user.token(), personalId, "1");
        createRecord(user.token(), globalId, "2");

        mockMvc.perform(withToken(delete("/user/" + user.id()), adminToken()))
                .andExpect(status().isNoContent());

        mockMvc.perform(withToken(get("/record").param("category_id", String.valueOf(globalId)), adminToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.user_id == " + user.id() + ")]", hasSize(0)));
        mockMvc.perform(withToken(delete("/category/" + personalId), adminToken()))
                .andExpect(status().isNotFound());
        mockMvc.perform(withToken(delete("/category/" + globalId), adminToken()))
                .andExpect(status().isNoContent());
    }
}
