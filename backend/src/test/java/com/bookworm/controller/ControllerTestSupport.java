package com.bookworm.controller;

import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

import com.bookworm.exception.GlobalExceptionHandler;
import java.util.Map;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Builds a standalone MockMvc (no Spring context, no database, no real JWT decoding) around one controller with the
 * production {@link GlobalExceptionHandler}, and lets tests pick the caller by putting a JWT into the security
 * context - which is exactly what {@code CurrentUser} reads.
 */
final class ControllerTestSupport {

    private ControllerTestSupport() {
    }

    static MockMvc mvc(Object controller) {
        return standaloneSetup(controller).setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    static void authenticateAs(int userId, String role) {
        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "HS256").subject(String.valueOf(userId))
                .claims(c -> c.putAll(Map.of("role", role))).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    static void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }
}
