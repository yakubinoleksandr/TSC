package ua.kpi.expenses.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import ua.kpi.expenses.client.TokenInfo;
import ua.kpi.expenses.client.UserServiceClient;
import ua.kpi.expenses.common.ErrorResponse;
import ua.kpi.expenses.common.ServiceUnavailableException;
import ua.kpi.expenses.common.UnauthorizedException;

/**
 * Authenticates a request by asking the User Service (gRPC ValidateToken) about its Bearer token.
 * This service holds no JWT secret of its own. A missing or rejected token leaves the request anonymous,
 * so the security chain answers 401; an unreachable User Service yields 503.
 */
public class TokenAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger LOG = LoggerFactory.getLogger(TokenAuthenticationFilter.class);
    private static final String BEARER_PREFIX = "Bearer ";

    private final UserServiceClient userService;
    private final ObjectMapper objectMapper;

    /**
     * Creates the filter.
     *
     * @param userService gRPC client of the User Service
     * @param objectMapper JSON mapper for error bodies
     */
    public TokenAuthenticationFilter(UserServiceClient userService, ObjectMapper objectMapper) {
        this.userService = userService;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return request.getRequestURI().startsWith("/healthz");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            String token = header.substring(BEARER_PREFIX.length()).trim();
            try {
                authenticate(token, userService.validateToken(token));
            } catch (ServiceUnavailableException ex) {
                LOG.error("User Service is unavailable, request answered with 503");
                writeError(response, HttpStatus.SERVICE_UNAVAILABLE, "service_unavailable", ex.getMessage());
                return;
            } catch (UnauthorizedException ex) {
                LOG.warn("Bearer token rejected by the User Service");
                SecurityContextHolder.clearContext();
            }
        }
        chain.doFilter(request, response);
    }

    private static void authenticate(String token, TokenInfo info) {
        if (!info.valid() || info.roles().isEmpty()) {
            LOG.info("Request with an invalid or expired bearer token");
            return;
        }
        Role role;
        try {
            role = Role.fromValue(info.roles().get(0));
        } catch (IllegalArgumentException ex) {
            return;
        }
        CurrentUser principal = new CurrentUser(info.userId(), role, token);
        List<SimpleGrantedAuthority> authorities = List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(principal, null, authorities));
    }

    private void writeError(HttpServletResponse response, HttpStatus status, String code, String message)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getOutputStream(), new ErrorResponse(code, message));
    }
}
