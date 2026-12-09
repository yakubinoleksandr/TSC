package ua.kpi.expenses.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import ua.kpi.expenses.user.Role;
import ua.kpi.expenses.user.UserEntity;
import ua.kpi.expenses.user.UserRepository;

/**
 * Creates the first administrator at startup when ADMIN_NAME and ADMIN_PASSWORD are configured.
 */
@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(AdminBootstrap.class);

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final String adminName;
    private final String adminPassword;

    /**
     * Creates the bootstrap component.
     *
     * @param users           user repository
     * @param passwordEncoder Argon2 encoder
     * @param adminName       configured admin login (may be empty)
     * @param adminPassword   configured admin password (may be empty)
     */
    public AdminBootstrap(UserRepository users, PasswordEncoder passwordEncoder,
                          @Value("${app.bootstrap.admin.name:}") String adminName,
                          @Value("${app.bootstrap.admin.password:}") String adminPassword) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.adminName = adminName;
        this.adminPassword = adminPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (adminName.isBlank() || adminPassword.isBlank()) {
            return;
        }
        if (users.existsByNameIgnoreCase(adminName.trim())) {
            return;
        }
        users.save(new UserEntity(adminName.trim(), passwordEncoder.encode(adminPassword), Role.ADMIN));
        LOG.info("Bootstrap administrator '{}' created", adminName.trim());
    }
}
