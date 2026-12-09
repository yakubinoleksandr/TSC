package ua.kpi.users.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import ua.kpi.users.AbstractIntegrationTest;
import ua.kpi.users.user.UserRepository;

/**
 * End-to-end tests of registration, login and token verification.
 */
class AuthApiTest extends AbstractIntegrationTest {

    @Autowired
    private UserRepository users;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Test
    void registerCreatesUserWithDefaultRoleAndHidesSecrets() throws Exception {
        String name = uniqueName("reg");

        mockMvc.perform(post("/register").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(name, PASSWORD)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.name").value(name))
                .andExpect(jsonPath("$.role").value("user"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.password_hash").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void passwordIsStoredAsArgon2HashNotPlainText() throws Exception {
        String name = uniqueName("hash");
        register(name);

        String stored = users.findByNameIgnoreCase(name).orElseThrow().getPasswordHash();

        assertThat(stored).startsWith("$argon2id$");
        assertThat(stored).doesNotContain(PASSWORD);
    }

    @Test
    void duplicateNameIsRejectedIgnoringCase() throws Exception {
        String name = uniqueName("dup");
        register(name);

        mockMvc.perform(post("/register").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(name.toUpperCase(), PASSWORD)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("conflict"));
    }

    @Test
    void registrationInputIsValidated() throws Exception {
        mockMvc.perform(post("/register").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(uniqueName("weak"), "short")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"));
        mockMvc.perform(post("/register").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials("  ", PASSWORD)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/register").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void loginReturnsSignedJwtWithRolesClaim() throws Exception {
        TestUser user = newUser("login");

        mockMvc.perform(post("/login").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(user.name(), PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token_type").value("Bearer"))
                .andExpect(jsonPath("$.expires_in").isNumber())
                .andExpect(jsonPath("$.access_token").isString());

        JWTClaimsSet claims = SignedJWT.parse(user.token()).getJWTClaimsSet();
        assertThat(claims.getSubject()).isEqualTo(String.valueOf(user.id()));
        assertThat(claims.getStringListClaim("roles")).containsExactly("user");
        assertThat(claims.getExpirationTime()).isAfter(claims.getIssueTime());
    }

    @Test
    void loginIsCaseInsensitiveForTheName() throws Exception {
        TestUser user = newUser("case");

        mockMvc.perform(post("/login").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(user.name().toUpperCase(), PASSWORD)))
                .andExpect(status().isOk());
    }

    @Test
    void wrongPasswordAndUnknownUserBothGive401() throws Exception {
        TestUser user = newUser("badpw");

        mockMvc.perform(post("/login").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(user.name(), "wrong-password")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("unauthorized"));
        mockMvc.perform(post("/login").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(uniqueName("ghost"), PASSWORD)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("unauthorized"));
    }

    @Test
    void loginInputIsValidated() throws Exception {
        mockMvc.perform(post("/login").contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"));
    }

    @Test
    void protectedEndpointWithoutTokenGives401() throws Exception {
        mockMvc.perform(get("/users"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", containsString("Bearer")))
                .andExpect(jsonPath("$.error").value("unauthorized"));
        mockMvc.perform(get("/user/1")).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/user/1/role")).andExpect(status().isUnauthorized());
    }

    @Test
    void malformedTokenGives401() throws Exception {
        mockMvc.perform(withToken(get("/users"), "this.is.not-a-jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("unauthorized"));
        mockMvc.perform(get("/users").header("Authorization", "Basic dXNlcjpwYXNz"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void expiredTokenGives401() throws Exception {
        TestUser user = newUser("expired");
        Instant twoHoursAgo = Instant.now().minusSeconds(7200);

        String expired = encode(jwtEncoder, user.id(), "user", twoHoursAgo, twoHoursAgo.plusSeconds(60));

        mockMvc.perform(withToken(get("/users"), expired))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("unauthorized"));
    }

    @Test
    void tokenSignedWithForeignKeyGives401() throws Exception {
        TestUser user = newUser("forged");
        SecretKeySpec foreignKey = new SecretKeySpec(
                "foreign-secret-key-foreign-secret-key-0123456789".getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        JwtEncoder foreignEncoder = new NimbusJwtEncoder(new ImmutableSecret<>(foreignKey));

        String forged = encode(foreignEncoder, user.id(), "admin", Instant.now(), Instant.now().plusSeconds(600));

        mockMvc.perform(withToken(get("/users"), forged))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tamperedTokenGives401() throws Exception {
        TestUser user = newUser("tamper");
        String[] parts = user.token().split("\\.");
        String tampered = parts[0] + "." + parts[1] + "." + parts[2].substring(0, parts[2].length() - 2) + "xx";

        mockMvc.perform(withToken(get("/users"), tampered))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void registerAndLoginAreNotProtectedAndHealthIsPublic() throws Exception {
        mockMvc.perform(get("/healthz/live")).andExpect(status().isOk());
        mockMvc.perform(get("/healthz/ready")).andExpect(status().isOk());
        mockMvc.perform(post("/login").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", not("unauthorized")));
    }

    private static String encode(JwtEncoder encoder, long userId, String role, Instant issuedAt, Instant expiresAt) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("expense-app")
                .subject(String.valueOf(userId))
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .claim("roles", List.of(role))
                .build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }
}
