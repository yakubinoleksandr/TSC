package ua.kpi.expenses.user;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import ua.kpi.expenses.security.CurrentUser;

/**
 * REST endpoints for users. Role checks are declared in SecurityConfig.
 */
@RestController
public class UserController {

    private final UserService service;

    /**
     * Creates the controller.
     *
     * @param service user service
     */
    public UserController(UserService service) {
        this.service = service;
    }

    /**
     * GET /users (auditor, admin).
     *
     * @return all users
     */
    @GetMapping("/users")
    public List<UserResponse> list() {
        return service.findAll();
    }

    /**
     * GET /user/{id} (user: only self; auditor, admin: anybody).
     *
     * @param id  user id
     * @param jwt caller's token
     * @return the user
     */
    @GetMapping("/user/{id}")
    public UserResponse get(@PathVariable long id, @AuthenticationPrincipal Jwt jwt) {
        return service.getById(CurrentUser.from(jwt), id);
    }

    /**
     * PUT /user/{id}/role (admin).
     *
     * @param id      user id
     * @param request new role
     * @return updated user
     */
    @PutMapping("/user/{id}/role")
    public UserResponse changeRole(@PathVariable long id, @Valid @RequestBody ChangeRoleRequest request) {
        return service.changeRole(id, request.role());
    }

    /**
     * DELETE /user/{id} (admin).
     *
     * @param id user id
     * @return 204 No Content
     */
    @DeleteMapping("/user/{id}")
    public ResponseEntity<Void> delete(@PathVariable long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
