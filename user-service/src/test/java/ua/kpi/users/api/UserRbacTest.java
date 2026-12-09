package ua.kpi.users.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import ua.kpi.users.AbstractIntegrationTest;

/**
 * End-to-end tests of the access rules of the user endpoints (user / auditor / admin).
 */
class UserRbacTest extends AbstractIntegrationTest {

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
}
