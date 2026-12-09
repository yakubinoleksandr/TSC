package ua.kpi.expenses.auth;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.kpi.expenses.common.ConflictException;
import ua.kpi.expenses.common.UnauthorizedException;
import ua.kpi.expenses.user.Role;
import ua.kpi.expenses.user.UserEntity;
import ua.kpi.expenses.user.UserRepository;
import ua.kpi.expenses.user.UserResponse;

/**
 * Registration and login.
 */
@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final String dummyHash;

    /**
     * Creates the service.
     *
     * @param users           user repository
     * @param passwordEncoder Argon2 encoder
     * @param jwtService      token issuer
     */
    public AuthService(UserRepository users, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        // Verified against when the login does not exist, so response time does not reveal valid logins.
        this.dummyHash = passwordEncoder.encode("dummy-password-for-timing");
    }

    /**
     * Registers a new user with the default role "user".
     *
     * @param request registration data
     * @return created user
     */
    @Transactional
    public UserResponse register(RegisterRequest request) {
        String name = request.name().trim();
        if (users.existsByNameIgnoreCase(name)) {
            throw new ConflictException("User with name '" + name + "' already exists");
        }
        String hash = passwordEncoder.encode(request.password());
        try {
            return UserResponse.from(users.save(new UserEntity(name, hash, Role.USER)));
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("User with name '" + name + "' already exists");
        }
    }

    /**
     * Verifies credentials and issues an access token.
     *
     * @param request login data
     * @return access token
     */
    @Transactional(readOnly = true)
    public TokenResponse login(LoginRequest request) {
        UserEntity user = users.findByNameIgnoreCase(request.name().trim()).orElse(null);
        String hash = user != null ? user.getPasswordHash() : dummyHash;
        boolean passwordMatches = passwordEncoder.matches(request.password(), hash);
        if (user == null || !passwordMatches) {
            throw new UnauthorizedException("Invalid name or password");
        }
        return jwtService.issue(user);
    }
}
