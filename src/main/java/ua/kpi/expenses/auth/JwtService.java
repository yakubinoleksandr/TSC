package ua.kpi.expenses.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import ua.kpi.expenses.security.JwtProperties;
import ua.kpi.expenses.user.UserEntity;

/**
 * Issues signed access tokens carrying the user's roles in the "roles" claim.
 */
@Service
public class JwtService {

    private static final String ISSUER = "expense-app";

    private final JwtEncoder encoder;
    private final Duration ttl;
    private final Clock clock;

    /**
     * Creates the service.
     *
     * @param encoder    token signer
     * @param properties JWT settings
     * @param clock      clock used for iat/exp
     */
    public JwtService(JwtEncoder encoder, JwtProperties properties, Clock clock) {
        this.encoder = encoder;
        this.ttl = Duration.ofMinutes(properties.ttlMinutes());
        this.clock = clock;
    }

    /**
     * Issues an access token for a user.
     *
     * @param user authenticated user
     * @return token and its lifetime
     */
    public TokenResponse issue(UserEntity user) {
        Instant now = Instant.now(clock);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .subject(String.valueOf(user.getId()))
                .issuedAt(now)
                .expiresAt(now.plus(ttl))
                .claim("name", user.getName())
                .claim("roles", List.of(user.getRole().value()))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new TokenResponse(token, "Bearer", ttl.toSeconds());
    }
}
