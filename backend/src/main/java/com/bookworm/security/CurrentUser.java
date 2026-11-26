package com.bookworm.security;

import com.bookworm.entity.Role;
import com.bookworm.exception.ApiException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/** Resolves the caller from the validated JWT. Authorisation is always based on the token, never on client input. */
@Component
public class CurrentUser {

    /** Id of the authenticated user (guest or registered). */
    public int id() {
        return Integer.parseInt(token().getToken().getSubject());
    }

    /** Id of the authenticated user, rejecting guests. */
    public int requireRegistered() {
        JwtAuthenticationToken token = token();
        if (!Role.REGISTERED.name().equals(token.getToken().getClaimAsString(JwtService.ROLE_CLAIM))) {
            throw ApiException.forbidden("Please log in or register to use this feature");
        }
        return Integer.parseInt(token.getToken().getSubject());
    }

    private static JwtAuthenticationToken token() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken token) {
            return token;
        }
        throw ApiException.unauthorized("Authentication required");
    }
}
