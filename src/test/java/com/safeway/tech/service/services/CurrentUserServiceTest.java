package com.safeway.tech.service.services;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CurrentUserServiceTest {

    private final CurrentUserService currentUserService = new CurrentUserService();

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void throwsUnauthorizedWhenNotAuthenticated() {
        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                currentUserService::getCurrentUserId);

        assertEquals(HttpStatus.UNAUTHORIZED, ex.getStatusCode());
    }

    @Test
    void throwsForbiddenWhenTransportClaimIsMissing() {
        Jwt jwt = Jwt.withTokenValue("token").header("alg", "RS256")
                .subject(UUID.randomUUID().toString())
                .claim("role", "GUARDIAN")
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                currentUserService::getCurrentTransportId);

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
    }

    @Test
    void returnsUserIdAndTransportIdFromValidJwt() {
        UUID userId = UUID.randomUUID();
        UUID transportId = UUID.randomUUID();
        Jwt jwt = Jwt.withTokenValue("token").header("alg", "RS256")
                .subject(userId.toString())
                .claim("transport", transportId.toString())
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));

        assertEquals(userId, currentUserService.getCurrentUserId());
        assertEquals(transportId, currentUserService.getCurrentTransportId());
    }
}
