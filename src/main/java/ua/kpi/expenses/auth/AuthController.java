package ua.kpi.expenses.auth;

import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import ua.kpi.expenses.user.UserResponse;

/**
 * Public registration and login endpoints.
 */
@RestController
public class AuthController {

    private final AuthService service;

    /**
     * Creates the controller.
     *
     * @param service authentication service
     */
    public AuthController(AuthService service) {
        this.service = service;
    }

    /**
     * POST /register.
     *
     * @param request registration data
     * @return 201 with the created user (role "user")
     */
    @PostMapping("/register")
    public ResponseEntity<UserResponse> register(@Valid @RequestBody RegisterRequest request) {
        UserResponse user = service.register(request);
        return ResponseEntity.created(URI.create("/user/" + user.id())).body(user);
    }

    /**
     * POST /login.
     *
     * @param request credentials
     * @return access token
     */
    @PostMapping("/login")
    public TokenResponse login(@Valid @RequestBody LoginRequest request) {
        return service.login(request);
    }
}
