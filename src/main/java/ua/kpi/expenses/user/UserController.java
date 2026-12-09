package ua.kpi.expenses.user;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for users.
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
     * GET /users.
     *
     * @return all users
     */
    @GetMapping("/users")
    public List<UserResponse> list() {
        return service.findAll();
    }

    /**
     * GET /user/{id}.
     *
     * @param id user id
     * @return the user
     */
    @GetMapping("/user/{id}")
    public UserResponse get(@PathVariable long id) {
        return service.getById(id);
    }

    /**
     * POST /user.
     *
     * @param request user data
     * @return 201 with the created user
     */
    @PostMapping("/user")
    public ResponseEntity<UserResponse> create(@Valid @RequestBody CreateUserRequest request) {
        UserResponse user = service.create(request.name());
        return ResponseEntity.created(URI.create("/user/" + user.id())).body(user);
    }

    /**
     * DELETE /user/{id}.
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
